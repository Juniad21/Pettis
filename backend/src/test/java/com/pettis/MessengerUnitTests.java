package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pettis.auth.model.User;
import com.pettis.auth.repository.UserRepository;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.security.JwtService;
import com.pettis.common.security.StompAuthInterceptor;
import com.pettis.common.security.StompPrincipal;
import com.pettis.communities.dto.CommunityDtos.CommunityDetail;
import com.pettis.communities.dto.CommunityDtos.CreateCommunityRequest;
import com.pettis.communities.dto.CommunityDtos.CreateThreadRequest;
import com.pettis.communities.dto.CommunityDtos.PostRequest;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityTopic;
import com.pettis.communities.repository.CommunityMemberRepository;
import com.pettis.messaging.dto.ChatDtos.PresenceView;
import com.pettis.messaging.dto.ChatDtos.RoomMessageView;
import com.pettis.messaging.dto.ChatDtos.RoomSummary;
import com.pettis.messaging.dto.MessagingDtos.MessageView;
import com.pettis.messaging.dto.MessagingDtos.ReactionRequest;
import com.pettis.messaging.dto.MessagingDtos.SendMessageRequest;
import com.pettis.messaging.dto.MessagingDtos.StartConversationRequest;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.messaging.service.ChatSupport;
import com.pettis.messaging.service.CommunityChatService;
import com.pettis.messaging.service.PresenceService;
import com.pettis.messaging.service.StickerCatalog;
import com.pettis.notifications.dto.NotificationDtos.NotificationView;
import com.pettis.notifications.model.NotificationType;
import com.pettis.notifications.model.UserNotification;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

/**
 * Real-time messenger unit tests (STOMP security, message types and limits, reactions, replies, unsend, presence,
 * unread counts and notification rules). Plain JUnit with the in-memory fakes in {@link CommunityFakes}; the realtime
 * gateway records pushes instead of sending them.
 */
class MessengerUnitTests {

    private static final String UUID = "123e4567-e89b-12d3-a456-426614174000";

    // ---------- STOMP security ----------

    private static final AppProperties JWT_PROPS = new AppProperties(null, null, "Asia/Dhaka",
            new AppProperties.Jwt("unit-test-secret-unit-test-secret-0123456789abcdef", 60), null, null, null, null);

    private static StompAuthInterceptor interceptor(JwtService jwt) {
        User alice = CommunityFakes.user(1L, "Alice Rahman");
        UserRepository users = proxy(UserRepository.class, (name, args) -> switch (name) {
            case "findByEmail" -> alice.getEmail().equals(args[0]) ? Optional.of(alice) : Optional.empty();
            default -> throw new AssertionError(name);
        });
        CommunityMember member = new CommunityMember();
        CommunityMemberRepository members = proxy(CommunityMemberRepository.class, (name, args) -> switch (name) {
            // Alice is a member of community 5 only
            case "findMembership" -> args[0].equals(5L) && args[1].equals(1L) ? Optional.of(member) : Optional.empty();
            default -> throw new AssertionError(name);
        });
        return new StompAuthInterceptor(jwt, users, members);
    }

    private static Message<byte[]> frame(StompCommand cmd, String destination, String auth, StompPrincipal user) {
        StompHeaderAccessor acc = StompHeaderAccessor.create(cmd);
        if (destination != null) {
            acc.setDestination(destination);
        }
        if (auth != null) {
            acc.setNativeHeader("Authorization", auth);
        }
        if (user != null) {
            acc.setUser(user);
        }
        acc.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], acc.getMessageHeaders());
    }

    @Test
    void stompConnectNeedsAValidToken() {
        JwtService jwt = new JwtService(JWT_PROPS);
        StompAuthInterceptor in = interceptor(jwt);

        for (String bad : new String[] {null, "", "Basic abc", "Bearer not-a-jwt", "Bearer " + jwt.generate("x@y.z")}) {
            MessageDeliveryException e = assertThrows(MessageDeliveryException.class,
                    () -> in.preSend(frame(StompCommand.CONNECT, null, bad, null), null));
            assertEquals(StompAuthInterceptor.AUTH_REQUIRED, e.getMessage());
        }

        Message<byte[]> ok = frame(StompCommand.CONNECT, null, "Bearer " + jwt.generate("user1@example.com"), null);
        in.preSend(ok, null);
        StompPrincipal p = assertInstanceOf(StompPrincipal.class, StompHeaderAccessor.wrap(ok).getUser());
        assertEquals(1L, p.userId());
        assertEquals("1", p.getName(), "the principal name is the user id (for /user destinations)");
    }

    @Test
    void stompSubscriptionsAreLimitedToOwnQueuesAndMemberRooms() {
        StompAuthInterceptor in = interceptor(new JwtService(JWT_PROPS));
        StompPrincipal alice = new StompPrincipal(1L, "Alice Rahman");

        for (String open : List.of("/user/queue/messages", "/user/queue/notifications", "/topic/presence",
                "/topic/community.5")) {
            in.preSend(frame(StompCommand.SUBSCRIBE, open, null, alice), null);
        }
        for (String closed : List.of("/topic/community.6", "/topic/community.5x", "/topic/other", "/queue/messages",
                "/user/2/queue/messages", "/topic/community.")) {
            MessageDeliveryException e = assertThrows(MessageDeliveryException.class,
                    () -> in.preSend(frame(StompCommand.SUBSCRIBE, closed, null, alice), null), closed);
            assertEquals(StompAuthInterceptor.NOT_ALLOWED, e.getMessage());
        }
        // Without an authenticated session nothing can be subscribed or sent
        assertThrows(MessageDeliveryException.class,
                () -> in.preSend(frame(StompCommand.SUBSCRIBE, "/topic/presence", null, null), null));
        assertThrows(MessageDeliveryException.class,
                () -> in.preSend(frame(StompCommand.SEND, "/app/typing", null, null), null));
        in.preSend(frame(StompCommand.SEND, "/app/typing", null, alice), null);
    }

    // ---------- Message types and limits ----------

    private static SendMessageRequest typed(ChatMessageType type, String body, String sticker, String url) {
        return new SendMessageRequest(body, type, sticker, url, null, 800, 600, null);
    }

    @Test
    void messageTypesAreValidated() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();

        assertEquals("body", field(() -> f.messaging.send(f.alice, id, typed(ChatMessageType.TEXT, "  ", null, null))));
        assertEquals("body", field(() -> f.messaging.send(f.alice, id,
                typed(ChatMessageType.IMAGE, "x".repeat(1001), null, CommunityFakes.BACKEND + "/uploads/" + UUID + ".jpg"))));
        assertEquals("stickerKey", field(() -> f.messaging.send(f.alice, id,
                typed(ChatMessageType.STICKER, null, "happy-paws/unknown", null))));
        assertEquals("mediaUrl", field(() -> f.messaging.send(f.alice, id, typed(ChatMessageType.IMAGE, null, null, null))));
        assertEquals("mediaUrl", field(() -> f.messaging.send(f.alice, id,
                typed(ChatMessageType.IMAGE, null, null, "https://elsewhere.example/cat.jpg"))));
        assertEquals("mediaUrl", field(() -> f.messaging.send(f.alice, id,
                typed(ChatMessageType.VIDEO, null, null, CommunityFakes.BACKEND + "/uploads/" + UUID + ".jpg"))),
                "a photo link cannot be sent as a video");
        assertTrue(f.messages.isEmpty(), "nothing invalid was stored");

        MessageView sticker = f.messaging.send(f.alice, id, typed(ChatMessageType.STICKER, "ignored", "happy-paws/wag", null));
        assertEquals(ChatMessageType.STICKER, sticker.messageType());
        assertEquals("", sticker.body(), "a sticker never carries text");
        MessageView photo = f.messaging.send(f.alice, id,
                typed(ChatMessageType.IMAGE, "Look!", null, CommunityFakes.BACKEND + "/uploads/" + UUID + ".jpg"));
        assertEquals(CommunityFakes.BACKEND + "/uploads/" + UUID + ".jpg", photo.mediaUrl());
        assertEquals("Look!", photo.body());
        MessageView video = f.messaging.send(f.alice, id,
                typed(ChatMessageType.VIDEO, null, null, CommunityFakes.BACKEND + "/uploads/" + UUID + ".mp4"));
        assertEquals(ChatMessageType.VIDEO, video.messageType());

        assertEquals(40, StickerCatalog.KEYS.size(), "about 40 original stickers in packs");
        assertTrue(StickerCatalog.PACKS.size() >= 4);
    }

    @Test
    void uploadsCheckTypeSizeAndContent() {
        CommunityFakes f = new CommunityFakes();
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};

        assertEquals("file", field(() -> f.media.upload(1L, "image/gif", "a.gif", 10, new ByteArrayInputStream(png))),
                "only jpg, png, webp, mp4 and webm");
        assertEquals("file", field(() -> f.media.upload(1L, "image/png", "a.png", 8L * 1024 * 1024 + 1,
                new ByteArrayInputStream(png))), "photos up to 8 MB");
        assertEquals("file", field(() -> f.media.upload(1L, "video/mp4", "a.mp4", 25L * 1024 * 1024 + 1,
                new ByteArrayInputStream(new byte[16]))), "videos up to 25 MB");
        assertEquals("file", field(() -> f.media.upload(1L, "image/png", "a.png", 0,
                new ByteArrayInputStream(new byte[0]))), "empty file");
        assertEquals("file", field(() -> f.media.upload(1L, "image/png", "fake.png", 9,
                new ByteArrayInputStream("not a png".getBytes()))), "content must match the type");
    }

    @Test
    void roomChatSharesTheThirtyPerMinuteLimit() {
        CommunityFakes f = new CommunityFakes();
        Long room = community(f, f.alice, "Cat Corner").id();
        for (int i = 0; i < 30; i++) {
            f.chat.send(f.alice, room, new SendMessageRequest("Message " + i));
        }
        ApiException e = assertThrows(ApiException.class,
                () -> f.chat.send(f.alice, room, new SendMessageRequest("one too many")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        f.advance(Duration.ofSeconds(61));
        f.chat.send(f.alice, room, new SendMessageRequest("after a minute"));
    }

    // ---------- Reactions, replies, unsend ----------

    @Test
    void reactionsAreOnePerPersonAndToggle() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        Long msg = f.messaging.send(f.alice, id, new SendMessageRequest("Hi Bob")).id();

        MessageView v = f.messaging.react(f.bob, msg, new ReactionRequest("\u2764\uFE0F"));
        assertEquals(1, v.reactions().size());
        assertEquals("\u2764\uFE0F", v.reactions().get(0).emoji());
        assertTrue(v.reactions().get(0).mine());

        v = f.messaging.react(f.bob, msg, new ReactionRequest("\uD83D\uDC4D"));
        assertEquals(1, f.reactions.size(), "a new emoji replaces the old one");
        assertEquals("\uD83D\uDC4D", v.reactions().get(0).emoji());

        f.messaging.react(f.alice, msg, new ReactionRequest("\uD83D\uDC4D"));
        v = f.messaging.react(f.alice, msg, new ReactionRequest("\uD83D\uDE02"));
        assertEquals(2, f.reactions.size());
        v = f.messaging.react(f.alice, msg, new ReactionRequest("\uD83D\uDE02"));
        assertEquals(1, f.reactions.size(), "the same emoji again removes it");
        assertEquals(1, v.reactions().get(0).count());
        assertFalse(v.reactions().get(0).mine(), "seen by Alice, Bob's reaction is not hers");

        assertThrows(RuntimeException.class, () -> f.messaging.react(f.bob, msg, new ReactionRequest("\uD83D\uDCA9")));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.messaging.react(f.carol, msg, new ReactionRequest("\uD83D\uDC4D"))).getStatus());
        assertEquals(ChatSupport.REACTIONS.size(), 6);
        assertFalse(f.pushed("user:1", "dm.update").isEmpty(), "both people get the update live");
        assertFalse(f.pushed("user:2", "dm.update").isEmpty());
    }

    @Test
    void repliesQuoteAMessageOfTheSameChatOnly() {
        CommunityFakes f = new CommunityFakes();
        Long ab = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        Long ac = f.messaging.startConversation(f.alice, new StartConversationRequest(3L)).id();
        Long first = f.messaging.send(f.alice, ab, new SendMessageRequest("Walk at 6?")).id();
        Long other = f.messaging.send(f.alice, ac, new SendMessageRequest("Hi Carol")).id();

        MessageView reply = f.messaging.send(f.bob, ab,
                new SendMessageRequest("Yes!", null, null, null, null, null, null, first));
        assertEquals(first, reply.replyTo().id());
        assertEquals("Walk at 6?", reply.replyTo().preview());
        assertEquals("Alice Rahman", reply.replyTo().sender().displayName());

        assertEquals("replyToMessageId", field(() -> f.messaging.send(f.bob, ab,
                new SendMessageRequest("Hm", null, null, null, null, null, null, other))));
        assertEquals("replyToMessageId", field(() -> f.messaging.send(f.bob, ab,
                new SendMessageRequest("Hm", null, null, null, null, null, null, 9999L))));
    }

    @Test
    void unsendIsForTheSenderAndClearsTheContent() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        Long msg = f.messaging.send(f.alice, id, new SendMessageRequest("Oops, wrong chat")).id();
        assertEquals(1, f.messaging.unreadCount(f.bob).count());

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> f.messaging.unsend(f.bob, msg)).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.messaging.unsend(f.carol, msg)).getStatus());

        MessageView gone = f.messaging.unsend(f.alice, msg);
        assertTrue(gone.deleted());
        assertEquals("", gone.body());
        assertEquals("", f.messages.get(0).getBody(), "the text is gone from storage too");
        assertEquals(ChatSupport.REMOVED_TEXT, f.messaging.listConversations(f.bob).get(0).lastMessage());
        assertEquals(0, f.messaging.unreadCount(f.bob).count(), "a removed message is not unread");
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> f.messaging.react(f.bob, msg, new ReactionRequest("\uD83D\uDC4D"))).getStatus());
        f.messaging.unsend(f.alice, msg); // twice is fine
    }

    // ---------- Presence ----------

    @Test
    void presenceFollowsSessionsAndPolling() {
        CommunityFakes f = new CommunityFakes();
        PresenceService p = f.presence;

        p.connect("s1", 1L);
        p.connect("s2", 1L);
        assertTrue(p.isOnline(1L));
        assertEquals(1, f.pushed("presence", "presence").size(), "one 'online' push for two tabs");

        p.disconnect("s1");
        assertTrue(p.isOnline(1L), "still online in the other tab");
        p.disconnect("s2");
        assertFalse(p.isOnline(1L));
        assertEquals(2, f.pushed("presence", "presence").size());
        PresenceView seen = p.presenceOf(List.of(1L)).get(0);
        assertFalse(seen.online());
        assertTrue(seen.lastSeenAt() != null, "last seen is kept");

        p.connect("s3", 2L);
        p.viewing("s3", PresenceService.DM, 7L);
        assertTrue(p.isViewing(2L, PresenceService.DM, 7L));
        assertFalse(p.isViewing(2L, PresenceService.DM, 8L));
        assertFalse(p.isViewing(2L, PresenceService.ROOM, 7L));

        // Polling fallback: online while heartbeats come, offline after the timeout
        p.pollingHeartbeat(3L, PresenceService.ROOM, 4L);
        assertTrue(p.isOnline(3L));
        assertTrue(p.isViewing(3L, PresenceService.ROOM, 4L));
        f.advance(PresenceService.POLLING_TIMEOUT.plusSeconds(5));
        p.sweep();
        assertFalse(p.isOnline(3L));
    }

    @Test
    void messagesToAnOnlineRecipientAreDelivered() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        MessageView offline = f.messaging.send(f.alice, id, new SendMessageRequest("Are you there?"));
        assertNull(offline.deliveredAt());

        f.presence.connect("b", 2L);
        assertEquals(1, f.messaging.markDelivered(2L), "connecting marks waiting messages delivered");
        MessageView online = f.messaging.send(f.alice, id, new SendMessageRequest("Hi again"));
        assertTrue(online.deliveredAt() != null);
    }

    // ---------- Unread counts and notification rules ----------

    @Test
    void directMessagesNotifyOnlyWhenNotViewingAndAggregate() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        f.messaging.send(f.alice, id, new SendMessageRequest("One"));
        f.messaging.send(f.alice, id, new SendMessageRequest("Two"));

        List<UserNotification> bob = f.notificationsOf(f.bob);
        assertEquals(1, bob.size(), "messages of one chat are grouped");
        assertEquals(NotificationType.MESSAGE, bob.get(0).getType());
        assertEquals(2, bob.get(0).getCount());
        assertEquals("2 new messages from Alice Rahman", bob.get(0).getTitle());
        assertEquals(2, f.pushed("user:2", "notification").size(), "pushed live each time");
        assertTrue(f.notificationsOf(f.alice).isEmpty(), "never to the sender");

        // Bob opens the chat: his notification is read, the count is 0
        f.messaging.markRead(f.bob, id);
        assertTrue(bob.get(0).getReadAt() != null);
        assertEquals(0, f.notificationCenter.unreadCount(f.bob).count());

        // While Bob is looking at this chat, no notification is made
        f.presence.connect("b", 2L);
        f.presence.viewing("b", PresenceService.DM, id);
        f.messaging.send(f.alice, id, new SendMessageRequest("Three"));
        assertEquals(0, f.notificationCenter.unreadCount(f.bob).count());

        // Looking somewhere else: a new group starts
        f.presence.viewing("b", PresenceService.ROOM, 99L);
        f.messaging.send(f.alice, id, new SendMessageRequest("Four"));
        assertEquals(1, f.notificationCenter.unreadCount(f.bob).count());
        assertEquals("New message from Alice Rahman", f.notificationsOf(f.bob).get(1).getTitle());
    }

    @Test
    void roomMessagesAggregateMentionsStandApartAndUnreadCounts() {
        CommunityFakes f = new CommunityFakes();
        CommunityDetail c = community(f, f.alice, "Dog Lovers Bangladesh");
        f.communityService.join(f.bob, c.id());
        f.communityService.join(f.carol, c.id());

        // The owner hears about new members
        List<UserNotification> joined = f.notificationsOf(f.alice);
        assertEquals(2, joined.size());
        assertTrue(joined.stream().allMatch(n -> n.getType() == NotificationType.MEMBER_JOINED));
        assertEquals("Bob Karim joined Dog Lovers Bangladesh", joined.get(0).getTitle());

        f.chat.send(f.alice, c.id(), new SendMessageRequest("Morning walk at 6!"));
        f.chat.send(f.alice, c.id(), new SendMessageRequest("sticker", ChatMessageType.STICKER, "happy-paws/wag",
                null, null, null, null, null));
        f.chat.send(f.alice, c.id(), new SendMessageRequest("@Bob Karim bring the ball"));

        List<UserNotification> carol = f.notificationsOf(f.carol);
        assertEquals(1, carol.size(), "one grouped notification for the room");
        assertEquals("3 new messages in Dog Lovers Bangladesh", carol.get(0).getTitle());
        List<UserNotification> bob = f.notificationsOf(f.bob);
        assertEquals(2, bob.size());
        assertTrue(bob.stream().anyMatch(n -> n.getType() == NotificationType.MENTION
                && n.getTitle().equals("Alice Rahman mentioned you in Dog Lovers Bangladesh")));
        assertTrue(bob.stream().anyMatch(n -> n.getType() == NotificationType.COMMUNITY_MESSAGE && n.getCount() == 2));
        assertEquals(3, f.pushed("room:" + c.id(), "room.message").size(), "broadcast to the room topic");

        RoomSummary summary = rooms(f, f.carol).get(0);
        assertEquals(3, summary.unreadCount());
        f.chat.markRead(f.carol, c.id());
        assertEquals(0, rooms(f, f.carol).get(0).unreadCount());
        assertTrue(carol.get(0).getReadAt() != null, "reading the room reads its notification");

        // Viewing the room: no notification for that member
        f.presence.connect("c", 3L);
        f.presence.viewing("c", PresenceService.ROOM, c.id());
        f.chat.send(f.alice, c.id(), new SendMessageRequest("Anyone?"));
        assertEquals(0, f.notificationCenter.unreadCount(f.carol).count());
    }

    @Test
    void roomChatIsForMembersOnly() {
        CommunityFakes f = new CommunityFakes();
        Long id = community(f, f.alice, "Cat Corner").id();
        ApiException notMember = assertThrows(ApiException.class, () -> f.chat.messages(f.bob, id, null, null, null));
        assertEquals(HttpStatus.FORBIDDEN, notMember.getStatus());
        assertEquals(CommunityChatService.MEMBERS_ONLY, notMember.getMessage());
        assertThrows(ApiException.class, () -> f.chat.send(f.bob, id, new SendMessageRequest("hi")));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.chat.messages(f.alice, 999L, null, null, null)).getStatus());

        f.communityService.join(f.bob, id);
        RoomMessageView m = f.chat.send(f.bob, id, new SendMessageRequest("Hello cats"));
        assertTrue(m.mine());
        assertEquals(1, f.chat.messages(f.alice, id, null, null, null).items().size());
        assertTrue(f.chat.onlineMembers(f.alice, id).stream().anyMatch(x -> x.role() == CommunityRole.OWNER));

        // Room unsend and reactions follow the same rules as direct messages
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> f.chat.unsend(f.alice, id, m.id())).getStatus());
        f.chat.react(f.alice, id, m.id(), new ReactionRequest("\uD83D\uDC3E"));
        assertTrue(f.chat.unsend(f.bob, id, m.id()).deleted());
    }

    @Test
    void threadRepliesNotifyTheStarterButNotThemselves() {
        CommunityFakes f = new CommunityFakes();
        Long id = community(f, f.alice, "Training Tips").id();
        f.communityService.join(f.bob, id);
        Long thread = f.discussions.createThread(f.alice, id, new CreateThreadRequest("Recall tips?", "Help")).id();

        f.discussions.reply(f.bob, thread, new PostRequest("Start indoors."));
        f.discussions.reply(f.alice, thread, new PostRequest("Thanks!"));

        List<UserNotification> replies = f.notificationsOf(f.alice).stream()
                .filter(n -> n.getType() == NotificationType.NEW_REPLY).toList();
        assertEquals(1, replies.size());
        assertEquals("Bob Karim replied to \"Recall tips?\"", replies.get(0).getTitle());
        assertTrue(f.notificationsOf(f.bob).stream().noneMatch(n -> n.getType() == NotificationType.NEW_REPLY));
    }

    @Test
    void notificationsAreOwnedAndCanBeReadOrDeleted() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        f.messaging.send(f.alice, id, new SendMessageRequest("Hi"));
        Long carolChat = f.messaging.startConversation(f.carol, new StartConversationRequest(2L)).id();
        f.messaging.send(f.carol, carolChat, new SendMessageRequest("Hello"));

        List<NotificationView> page = f.notificationCenter.list(f.bob, 0, 20, false).items();
        assertEquals(2, page.size());
        Long first = page.get(0).id();
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.notificationCenter.markRead(f.alice, first)).getStatus(), "someone else's: 404");
        assertTrue(f.notificationCenter.markRead(f.bob, first).read());
        assertEquals(1, f.notificationCenter.list(f.bob, 0, 20, true).items().size(), "unread only");
        f.notificationCenter.markAllRead(f.bob);
        assertEquals(0, f.notificationCenter.unreadCount(f.bob).count());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.notificationCenter.delete(f.carol, first)).getStatus());
        f.notificationCenter.delete(f.bob, first);
        assertEquals(1, f.notificationsOf(f.bob).size());
    }

    @Test
    void blockedSendersDoNotCountAsUnread() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        f.messaging.send(f.alice, id, new SendMessageRequest("Hi"));
        assertEquals(1, f.messaging.unreadCount(f.bob).count());
        f.messaging.block(f.bob, 1L);
        assertEquals(0, f.messaging.unreadCount(f.bob).count(), "the badge can be cleared by blocking");
        assertEquals(0, f.messaging.listConversations(f.bob).get(0).unreadCount());
    }

    // ---------- helpers ----------

    private static CommunityDetail community(CommunityFakes f, User owner, String name) {
        return f.communityService.create(owner, new CreateCommunityRequest(name, CommunityTopic.DOGS, "About " + name));
    }

    private static List<RoomSummary> rooms(CommunityFakes f, User u) {
        return f.chat.rooms(u, f.members.stream().filter(m -> m.getUser().getId().equals(u.getId())).toList());
    }

    private static String field(Runnable r) {
        CommunityFieldException e = assertThrows(CommunityFieldException.class, r::run);
        return e.getFieldErrors().keySet().iterator().next();
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.util.function.BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, args) ->
                switch (m.getName()) {
                    case "toString" -> "Fake" + type.getSimpleName();
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == args[0];
                    default -> handler.apply(m.getName(), args);
                });
    }
}
