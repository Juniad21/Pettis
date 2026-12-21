package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.CommunityThreadRateLimiter;
import com.pettis.common.ratelimit.DirectMessageRateLimiter;
import com.pettis.communities.dto.CommunityDtos;
import com.pettis.communities.dto.CommunityDtos.*;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityTopic;
import com.pettis.communities.service.CommunitySupport;
import com.pettis.communities.service.DiscussionService;
import com.pettis.messaging.dto.MessagingDtos;
import com.pettis.messaging.dto.MessagingDtos.*;
import com.pettis.messaging.service.MessagingService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Communities, group discussions and direct messages - plain JUnit with CommunityFakes, no Spring, no database. */
class CommunityUnitTests {

    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    // ---------- communities ----------

    @Test
    void communityNamesAreUniqueIgnoringCaseAndSlug() {
        CommunityFakes f = new CommunityFakes();
        CommunityDetail c = create(f, f.alice, "Cat Corner");
        assertEquals("cat-corner", c.slug());

        CommunityFieldException sameName = assertThrows(CommunityFieldException.class,
                () -> create(f, f.bob, "  cat   CORNER "));
        assertEquals(HttpStatus.CONFLICT, sameName.getStatus());
        assertEquals("A community with this name already exists", sameName.getFieldErrors().get("name"));

        CommunityFieldException sameSlug = assertThrows(CommunityFieldException.class,
                () -> create(f, f.bob, "Cat-Corner!"));
        assertEquals(HttpStatus.CONFLICT, sameSlug.getStatus());
        assertTrue(sameSlug.getFieldErrors().containsKey("name"));

        assertThrows(CommunityFieldException.class, () -> create(f, f.bob, "!!!"), "no letters or digits");
        assertEquals(1, f.communities.size());
    }

    @Test
    void createDtoValidatesNameTopicAndDescription() {
        assertFalse(VALIDATOR.validate(new CreateCommunityRequest("ab", CommunityTopic.CATS, null)).isEmpty());
        assertFalse(VALIDATOR.validate(new CreateCommunityRequest("x".repeat(61), CommunityTopic.CATS, null)).isEmpty());
        assertFalse(VALIDATOR.validate(new CreateCommunityRequest("Valid name", null, null)).isEmpty());
        assertFalse(VALIDATOR.validate(new CreateCommunityRequest("Valid name", CommunityTopic.CATS, "d".repeat(501)))
                .isEmpty());
        assertTrue(VALIDATOR.validate(new CreateCommunityRequest("Valid name", CommunityTopic.CATS, "ok")).isEmpty());
        assertFalse(VALIDATOR.validate(new PostRequest("r".repeat(2001))).isEmpty());
        assertFalse(VALIDATOR.validate(new CreateThreadRequest("t".repeat(121), "body")).isEmpty());
        assertFalse(VALIDATOR.validate(new CreateThreadRequest("Title", "b".repeat(3001))).isEmpty());
        assertFalse(VALIDATOR.validate(new SendMessageRequest("m".repeat(1001))).isEmpty());
        assertFalse(VALIDATOR.validate(new SendMessageRequest("   ")).isEmpty());
    }

    @Test
    void creatorIsOwnerAndMemberCountIsCounted() {
        CommunityFakes f = new CommunityFakes();
        CommunityDetail c = create(f, f.alice, "Dog Lovers");
        assertEquals(CommunityRole.OWNER, c.myRole());
        assertTrue(c.owner());
        assertEquals(1, c.memberCount());
        assertEquals("Alice Rahman", c.createdBy().displayName());

        f.communityService.join(f.bob, c.id());
        f.communityService.join(f.carol, c.id());
        assertEquals(3, f.communityService.get(f.alice, c.id()).memberCount());
        CommunitySummary card = f.communityService.list(f.carol, null, null, false, null, null).items().get(0);
        assertEquals(3, card.memberCount());
        assertTrue(card.joined());
        assertEquals(CommunityRole.MEMBER, card.myRole());
    }

    @Test
    void joinAndLeaveRules() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Birds and Parrots").id();

        CommunityDetail joined = f.communityService.join(f.bob, id);
        assertTrue(joined.joined());
        assertTrue(joined.canPost());
        assertFalse(joined.canModerate());
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ApiException.class, () -> f.communityService.join(f.bob, id)).getStatus());

        f.communityService.leave(f.bob, id, null);
        assertNull(f.roleOf(id, f.bob));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ApiException.class, () -> f.communityService.leave(f.bob, id, null)).getStatus());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> f.communityService.join(f.bob, 9999L)).getStatus());
    }

    @Test
    void ownerCannotLeaveAloneOrWithoutHandingOver() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Aquarium Hobbyists").id();

        ApiException alone = assertThrows(ApiException.class, () -> f.communityService.leave(f.alice, id, null));
        assertEquals(HttpStatus.CONFLICT, alone.getStatus());
        assertTrue(alone.getMessage().contains("only member"));

        f.communityService.join(f.bob, id);
        ApiException noHandover = assertThrows(ApiException.class, () -> f.communityService.leave(f.alice, id, null));
        assertEquals(HttpStatus.CONFLICT, noHandover.getStatus());
        assertTrue(noHandover.getMessage().contains("choose a member"));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.communityService.leave(f.alice, id, f.carol.getId())).getStatus(), "not a member");

        f.communityService.leave(f.alice, id, f.bob.getId());
        assertNull(f.roleOf(id, f.alice));
        assertEquals(CommunityRole.OWNER, f.roleOf(id, f.bob));
        assertEquals(1, f.communityService.get(f.bob, id).memberCount());
    }

    @Test
    void onlyTheOwnerChangesRolesAndOwnershipCanBeTransferred() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Training Tips").id();
        f.communityService.join(f.bob, id);
        f.communityService.join(f.carol, id);

        ApiException notOwner = assertThrows(ApiException.class, () -> f.communityService.changeRole(f.bob, id,
                f.carol.getId(), new RoleChangeRequest(CommunityRole.MODERATOR)));
        assertEquals(HttpStatus.FORBIDDEN, notOwner.getStatus());

        List<MemberView> list = f.communityService.changeRole(f.alice, id, f.bob.getId(),
                new RoleChangeRequest(CommunityRole.MODERATOR));
        assertEquals(List.of(CommunityRole.OWNER, CommunityRole.MODERATOR, CommunityRole.MEMBER),
                list.stream().map(MemberView::role).toList(), "owner, then moderators, then members");

        // a moderator still cannot change roles
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> f.communityService.changeRole(
                f.bob, id, f.carol.getId(), new RoleChangeRequest(CommunityRole.MODERATOR))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> f.communityService.changeRole(
                f.alice, id, f.alice.getId(), new RoleChangeRequest(CommunityRole.MEMBER))).getStatus());

        f.communityService.changeRole(f.alice, id, f.carol.getId(), new RoleChangeRequest(CommunityRole.OWNER));
        assertEquals(CommunityRole.OWNER, f.roleOf(id, f.carol));
        assertEquals(CommunityRole.MODERATOR, f.roleOf(id, f.alice), "the old owner becomes a moderator");
        assertEquals(1, f.members.stream().filter(m -> m.getRole() == CommunityRole.OWNER).count());
    }

    @Test
    void deleteIsOwnerOnlyAndNeedsConfirmationWithOtherMembers() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Rabbits and Small Pets").id();
        f.communityService.join(f.bob, id);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ApiException.class, () -> f.communityService.delete(f.bob, id, true)).getStatus());
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ApiException.class, () -> f.communityService.delete(f.alice, id, false)).getStatus());
        f.communityService.delete(f.alice, id, true);
        assertTrue(f.communities.isEmpty());
        assertTrue(f.members.isEmpty(), "memberships go with it");
    }

    @Test
    void listFiltersByTextTopicAndMine() {
        CommunityFakes f = new CommunityFakes();
        create(f, f.alice, "Cat Corner");
        Long dogs = f.communityService.create(f.alice, new CreateCommunityRequest("Dog Lovers", CommunityTopic.DOGS,
                "Walks and dog food")).id();
        f.communityService.join(f.bob, dogs);

        assertEquals(2, f.communityService.list(f.bob, null, null, false, null, null).totalElements());
        assertEquals(List.of("Dog Lovers"), names(f.communityService.list(f.bob, "food", null, false, null, null)));
        assertEquals(List.of("Dog Lovers"), names(f.communityService.list(f.bob, null, CommunityTopic.DOGS, false,
                null, null)));
        assertEquals(List.of("Dog Lovers"), names(f.communityService.list(f.bob, null, null, true, null, null)));
        assertTrue(f.communityService.list(f.carol, null, null, true, null, null).items().isEmpty());
        assertThrows(CommunityFieldException.class,
                () -> f.communityService.list(f.bob, null, null, false, null, 500));
    }

    // ---------- discussions ----------

    @Test
    void onlyMembersCanPostButAnyoneCanRead() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Cat Corner").id();
        ThreadSummary t = f.discussions.createThread(f.alice, id, new CreateThreadRequest("Litter tips", "Which litter?"));

        ApiException noThread = assertThrows(ApiException.class, () -> f.discussions.createThread(f.bob, id,
                new CreateThreadRequest("Hello", "Hi all")));
        assertEquals(HttpStatus.FORBIDDEN, noThread.getStatus());
        ApiException noReply = assertThrows(ApiException.class,
                () -> f.discussions.reply(f.bob, t.id(), new PostRequest("Me too")));
        assertEquals(HttpStatus.FORBIDDEN, noReply.getStatus());

        assertEquals(1, f.discussions.listThreads(f.bob, id, null, null).items().size(), "non-members can read");
        ThreadDetail d = f.discussions.getThread(f.bob, t.id(), null, null);
        assertFalse(d.canReply());
        assertNull(d.myRole());

        f.communityService.join(f.bob, id);
        PostView reply = f.discussions.reply(f.bob, t.id(), new PostRequest("Clumping works for us"));
        assertTrue(reply.mine());
        assertTrue(reply.canEdit());
        assertEquals(1, f.discussions.getThread(f.alice, t.id(), null, null).replyCount());
    }

    @Test
    void authorsEditAndDeleteOnlyTheirOwnReplies() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Cat Corner").id();
        f.communityService.join(f.bob, id);
        f.communityService.join(f.carol, id);
        Long thread = f.discussions.createThread(f.alice, id, new CreateThreadRequest("Food", "What food?")).id();
        Long bobPost = f.discussions.reply(f.bob, thread, new PostRequest("Wet food")).id();

        PostView edited = f.discussions.edit(f.bob, bobPost, new PostRequest("Wet food twice a day"));
        assertEquals("Wet food twice a day", edited.body());
        assertTrue(edited.editedAt() != null);

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> f.discussions.edit(f.carol, bobPost, new PostRequest("hacked"))).getStatus());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> f.discussions.delete(f.carol, bobPost)).getStatus(), "a plain member cannot delete others");
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.discussions.edit(f.bob, 9999L, new PostRequest("x"))).getStatus());
    }

    @Test
    void moderatorsAndOwnerRemoveAnyReplyAndRemovedRepliesShowAsRemoved() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Cat Corner").id();
        f.communityService.join(f.bob, id);
        f.communityService.join(f.carol, id);
        Long thread = f.discussions.createThread(f.alice, id, new CreateThreadRequest("Food", "What food?")).id();
        Long carolPost = f.discussions.reply(f.carol, thread, new PostRequest("Raw fish only!")).id();
        Long bobPost = f.discussions.reply(f.bob, thread, new PostRequest("Ask a vet")).id();

        // the owner removes Carol's reply
        PostView removed = f.discussions.delete(f.alice, carolPost);
        assertTrue(removed.deleted());
        assertEquals("[removed]", removed.body());
        assertNull(removed.author(), "a removed reply does not show its author");

        // Bob becomes a moderator and can remove too
        f.communityService.changeRole(f.alice, id, f.bob.getId(), new RoleChangeRequest(CommunityRole.MODERATOR));
        f.discussions.delete(f.bob, bobPost);

        ThreadDetail d = f.discussions.getThread(f.carol, thread, null, null);
        assertEquals(2, d.replies().items().size(), "removed replies keep their place");
        assertTrue(d.replies().items().stream().allMatch(p -> p.deleted() && p.body().equals("[removed]")
                && !p.canEdit() && !p.canDelete()));
        assertEquals(0, d.replyCount(), "removed replies are not counted");
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> f.discussions.edit(f.carol, carolPost, new PostRequest("back"))).getStatus());
        assertTrue(f.posts.stream().anyMatch(p -> p.getBody().equals("Raw fish only!")), "soft delete keeps the row");
    }

    @Test
    void lockedThreadTakesNoReplies() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Cat Corner").id();
        f.communityService.join(f.bob, id);
        Long thread = f.discussions.createThread(f.bob, id, new CreateThreadRequest("Food", "What food?")).id();
        Long post = f.discussions.reply(f.bob, thread, new PostRequest("First")).id();

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> f.discussions.lock(f.bob, thread, new LockRequest(true))).getStatus(), "members cannot lock");
        assertTrue(f.discussions.lock(f.alice, thread, new LockRequest(true)).locked());

        ApiException locked = assertThrows(ApiException.class,
                () -> f.discussions.reply(f.bob, thread, new PostRequest("Second")));
        assertEquals(HttpStatus.CONFLICT, locked.getStatus());
        assertEquals(DiscussionService.LOCKED, locked.getMessage());
        assertThrows(ApiException.class, () -> f.discussions.edit(f.bob, post, new PostRequest("edit")));
        assertFalse(f.discussions.getThread(f.bob, thread, null, null).canReply());

        f.discussions.lock(f.alice, thread, new LockRequest(false));
        f.discussions.reply(f.bob, thread, new PostRequest("Second"));
    }

    @Test
    void onlyOwnerOrModeratorPinsAndPinnedThreadsComeFirst() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Cat Corner").id();
        f.communityService.join(f.bob, id);
        Long first = f.discussions.createThread(f.bob, id, new CreateThreadRequest("Older", "a")).id();
        Long second = f.discussions.createThread(f.bob, id, new CreateThreadRequest("Newer", "b")).id();
        assertEquals(List.of(second, first), threadIds(f, id), "most recently active first");

        ApiException denied = assertThrows(ApiException.class,
                () -> f.discussions.pin(f.bob, first, new PinRequest(true)));
        assertEquals(HttpStatus.FORBIDDEN, denied.getStatus());

        assertTrue(f.discussions.pin(f.alice, first, new PinRequest(true)).pinned());
        assertEquals(List.of(first, second), threadIds(f, id), "pinned first");

        f.discussions.reply(f.bob, second, new PostRequest("bump"));
        assertEquals(List.of(first, second), threadIds(f, id), "a reply does not beat a pin");
    }

    @Test
    void newThreadsAreLimitedToFivePerHour() {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Cat Corner").id();
        for (int i = 0; i < CommunityThreadRateLimiter.PER_HOUR; i++) {
            f.discussions.createThread(f.alice, id, new CreateThreadRequest("Thread " + i, "body"));
        }
        ApiException tooMany = assertThrows(ApiException.class,
                () -> f.discussions.createThread(f.alice, id, new CreateThreadRequest("One more", "body")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, tooMany.getStatus());
        assertEquals(CommunityThreadRateLimiter.TOO_MANY, tooMany.getMessage());

        f.advance(Duration.ofMinutes(61));
        f.discussions.createThread(f.alice, id, new CreateThreadRequest("Later", "body"));
    }

    // ---------- messaging ----------

    @Test
    void onePairHasOneConversationWhoeverStartsIt() {
        CommunityFakes f = new CommunityFakes();
        ConversationView fromAlice = f.messaging.startConversation(f.alice, new StartConversationRequest(2L));
        ConversationView fromBob = f.messaging.startConversation(f.bob, new StartConversationRequest(1L));
        ConversationView again = f.messaging.startConversation(f.alice, new StartConversationRequest(2L));
        assertEquals(fromAlice.id(), fromBob.id());
        assertEquals(fromAlice.id(), again.id());
        assertEquals(1, f.conversations.size());
        assertEquals(1L, f.conversations.get(0).getUserA().getId(), "stored lowest id first");
        assertEquals("Bob Karim", fromAlice.otherUser().displayName());
        assertEquals("Alice Rahman", fromBob.otherUser().displayName());
    }

    @Test
    void cannotMessageYourselfOrAnUnknownUser() {
        CommunityFakes f = new CommunityFakes();
        CommunityFieldException self = assertThrows(CommunityFieldException.class,
                () -> f.messaging.startConversation(f.alice, new StartConversationRequest(1L)));
        assertEquals(HttpStatus.BAD_REQUEST, self.getStatus());
        assertEquals("You cannot message yourself", self.getFieldErrors().get("userId"));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> f.messaging.startConversation(f.alice, new StartConversationRequest(99L))).getStatus());
    }

    @Test
    void conversationsOfOthersAreNotFound() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        f.messaging.send(f.alice, id, new SendMessageRequest("Hi Bob"));
        for (Runnable r : List.<Runnable>of(
                () -> f.messaging.messages(f.carol, id, null, null, null),
                () -> f.messaging.send(f.carol, id, new SendMessageRequest("hi")),
                () -> f.messaging.markRead(f.carol, id))) {
            assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, r::run).getStatus());
        }
        assertTrue(f.messaging.listConversations(f.carol).isEmpty());
    }

    @Test
    void emptyConversationIsOnlyListedForTheStarter() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        assertEquals(1, f.messaging.listConversations(f.alice).size());
        assertTrue(f.messaging.listConversations(f.bob).isEmpty());
        f.messaging.send(f.alice, id, new SendMessageRequest("Hello"));
        assertEquals(1, f.messaging.listConversations(f.bob).size());
    }

    @Test
    void unreadCountsAndMarkAsRead() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        f.messaging.send(f.alice, id, new SendMessageRequest("One"));
        f.messaging.send(f.alice, id, new SendMessageRequest("Two"));

        ConversationView bobView = f.messaging.listConversations(f.bob).get(0);
        assertEquals(2, bobView.unreadCount());
        assertEquals("Two", bobView.lastMessage());
        assertFalse(bobView.lastMessageMine());
        assertEquals(2, f.messaging.unreadCount(f.bob).count());
        assertEquals(0, f.messaging.unreadCount(f.alice).count(), "your own messages are never unread for you");

        assertEquals(0, f.messaging.markRead(f.alice, id).markedRead(), "nothing to read for the sender");
        assertEquals(2, f.messaging.markRead(f.bob, id).markedRead());
        assertEquals(0, f.messaging.listConversations(f.bob).get(0).unreadCount());
        assertEquals(0, f.messaging.unreadCount(f.bob).count());
        assertTrue(f.messaging.messages(f.alice, id, null, null, null).items().stream()
                .allMatch(m -> m.readAt() != null), "the sender can see they were read");
    }

    @Test
    void pollingWithAfterIdReturnsOnlyNewMessagesAndPagesGoBackwards() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        List<Long> ids = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            ids.add(f.messaging.send(i % 2 == 0 ? f.bob : f.alice, id, new SendMessageRequest("m" + i)).id());
        }
        MessagePage latest = f.messaging.messages(f.alice, id, null, null, 3);
        assertEquals(List.of("m3", "m4", "m5"), latest.items().stream().map(MessageView::body).toList());
        assertTrue(latest.hasOlder());
        MessagePage older = f.messaging.messages(f.alice, id, null, ids.get(2), 3);
        assertEquals(List.of("m1", "m2"), older.items().stream().map(MessageView::body).toList());
        assertFalse(older.hasOlder());

        MessagePage newer = f.messaging.messages(f.bob, id, ids.get(3), null, null);
        assertEquals(List.of("m5"), newer.items().stream().map(MessageView::body).toList());
        assertTrue(f.messaging.messages(f.bob, id, ids.get(4), null, null).items().isEmpty());
        assertTrue(newer.items().get(0).sender().displayName().equals("Alice Rahman"));
        assertFalse(newer.items().get(0).mine());
    }

    @Test
    void blockingStopsDeliveryWithoutSayingWhy() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        f.messaging.send(f.alice, id, new SendMessageRequest("Hi Bob"));

        assertTrue(f.messaging.block(f.bob, f.alice.getId()).blocked());
        f.messaging.block(f.bob, f.alice.getId()); // twice is harmless
        assertEquals(1, f.blocks.size());

        ApiException undelivered = assertThrows(ApiException.class,
                () -> f.messaging.send(f.alice, id, new SendMessageRequest("Are you there?")));
        assertEquals(MessagingService.UNDELIVERED, undelivered.getMessage());
        assertFalse(undelivered.getMessage().toLowerCase(Locale.ROOT).contains("block"));
        assertEquals(1, f.messages.size(), "nothing is stored");

        assertTrue(f.messaging.listConversations(f.bob).get(0).blockedByMe(), "the blocker sees it as blocked");
        assertFalse(f.messaging.listConversations(f.alice).get(0).blockedByMe(), "the blocked user is not told");
        ApiException blockerSends = assertThrows(ApiException.class,
                () -> f.messaging.send(f.bob, id, new SendMessageRequest("hm")));
        assertEquals(HttpStatus.CONFLICT, blockerSends.getStatus());

        assertFalse(f.messaging.unblock(f.bob, f.alice.getId()).blocked());
        f.messaging.send(f.alice, id, new SendMessageRequest("Delivered now"));
        assertEquals(2, f.messages.size());
        assertThrows(ApiException.class, () -> f.messaging.block(f.alice, f.alice.getId()));
    }

    @Test
    void messagesAreLimitedToThirtyPerMinute() {
        CommunityFakes f = new CommunityFakes();
        Long id = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        for (int i = 0; i < DirectMessageRateLimiter.PER_MINUTE; i++) {
            f.messaging.send(f.alice, id, new SendMessageRequest("msg " + i));
        }
        ApiException tooMany = assertThrows(ApiException.class,
                () -> f.messaging.send(f.alice, id, new SendMessageRequest("one more")));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, tooMany.getStatus());
        assertEquals(DirectMessageRateLimiter.TOO_MANY, tooMany.getMessage());
        f.messaging.send(f.bob, id, new SendMessageRequest("Bob has his own quota"));

        f.advance(Duration.ofSeconds(61));
        f.messaging.send(f.alice, id, new SendMessageRequest("after a minute"));
    }

    @Test
    void peopleSearchMatchesDisplayNamesOnlyAndNeverLeaksContactDetails() throws Exception {
        CommunityFakes f = new CommunityFakes();
        for (int i = 0; i < 15; i++) {
            f.users.add(CommunityFakes.user(10L + i, "Rahim Uddin " + i));
        }
        List<PersonView> found = f.messaging.searchPeople(f.alice, "rahim");
        assertEquals(MessagingService.SEARCH_RESULTS, found.size(), "at most 10 results");

        List<PersonView> bob = f.messaging.searchPeople(f.alice, " bo ");
        assertEquals(List.of("Bob Karim"), bob.stream().map(PersonView::displayName).toList());
        assertTrue(f.messaging.searchPeople(f.alice, "alice").isEmpty(), "never the caller");
        assertTrue(f.messaging.searchPeople(f.alice, "user2@example").isEmpty(), "email is not searchable");
        assertTrue(f.messaging.searchPeople(f.alice, "01711").isEmpty(), "phone is not searchable");

        CommunityFieldException tooShort = assertThrows(CommunityFieldException.class,
                () -> f.messaging.searchPeople(f.alice, "b"));
        assertTrue(tooShort.getFieldErrors().containsKey("query"));
        assertThrows(CommunityFieldException.class, () -> f.messaging.searchPeople(f.alice, null));

        assertNoSecrets(f, JSON.writeValueAsString(found) + JSON.writeValueAsString(bob));
    }

    @Test
    void responsesNeverContainEmailPhoneOrPasswordHash() throws Exception {
        CommunityFakes f = new CommunityFakes();
        Long id = create(f, f.alice, "Cat Corner").id();
        f.communityService.join(f.bob, id);
        Long thread = f.discussions.createThread(f.bob, id, new CreateThreadRequest("Hello", "Hi")).id();
        f.discussions.reply(f.alice, thread, new PostRequest("Welcome"));
        Long conv = f.messaging.startConversation(f.alice, new StartConversationRequest(2L)).id();
        f.messaging.send(f.alice, conv, new SendMessageRequest("Hi Bob"));

        String json = String.join("\n",
                JSON.writeValueAsString(f.communityService.get(f.bob, id)),
                JSON.writeValueAsString(f.communityService.list(f.bob, null, null, false, null, null)),
                JSON.writeValueAsString(f.communityService.members(f.bob, id)),
                JSON.writeValueAsString(f.discussions.listThreads(f.bob, id, null, null)),
                JSON.writeValueAsString(f.discussions.getThread(f.bob, thread, null, null)),
                JSON.writeValueAsString(f.messaging.listConversations(f.bob)),
                JSON.writeValueAsString(f.messaging.messages(f.bob, conv, null, null, null)));
        assertNoSecrets(f, json);
        assertTrue(json.contains("Alice Rahman") && json.contains("Bob Karim"), "display names are shown");
    }

    @Test
    void noResponseDtoHasAnEmailPhoneOrPasswordField() {
        Set<Class<?>> seen = new HashSet<>();
        List<String> offending = new ArrayList<>();
        for (Class<?> holder : List.of(CommunityDtos.class, MessagingDtos.class)) {
            for (Class<?> c : holder.getDeclaredClasses()) {
                collectSensitive(c, seen, offending);
            }
        }
        assertTrue(seen.size() > 15, "all the records were checked: " + seen.size());
        assertTrue(offending.isEmpty(), "sensitive fields: " + offending);
    }

    // ---------- helpers ----------

    @Test
    void slugAndLikePatternHelpers() {
        assertEquals("dog-lovers-bangladesh", CommunitySupport.slugify("  Dog Lovers  Bangladesh! "));
        assertEquals("cafe-cats", CommunitySupport.slugify("Café Cats"));
        assertEquals("", CommunitySupport.slugify("!!!"));
        assertEquals("%", CommunitySupport.likePattern(" "));
        assertEquals("%50\\%\\_off%", CommunitySupport.likePattern("50%_off"));
        assertEquals("Hello wor…", CommunitySupport.preview("Hello   world again", 10));
    }

    private static CommunityDetail create(CommunityFakes f, User u, String name) {
        return f.communityService.create(u, new CreateCommunityRequest(name, CommunityTopic.CATS, "A place for " + name));
    }

    private static List<String> names(CommunityPage page) {
        return page.items().stream().map(CommunitySummary::name).toList();
    }

    private static List<Long> threadIds(CommunityFakes f, Long communityId) {
        return f.discussions.listThreads(f.alice, communityId, null, null).items().stream()
                .map(ThreadSummary::id).toList();
    }

    private static void assertNoSecrets(CommunityFakes f, String json) {
        for (User u : f.users) {
            for (String secret : List.of(u.getEmail(), u.getPhone(), u.getPasswordHash(), u.getNtfyTopic())) {
                assertFalse(json.contains(secret), "response leaks " + secret + ": " + json);
            }
        }
        String lower = json.toLowerCase(Locale.ROOT);
        for (String key : List.of("\"email\"", "\"phone\"", "password", "ntfy")) {
            assertFalse(lower.contains(key), "response has a " + key + " field: " + json);
        }
    }

    private static void collectSensitive(Class<?> c, Set<Class<?>> seen, List<String> offending) {
        if (!c.isRecord() || !seen.add(c)) {
            return;
        }
        for (RecordComponent rc : c.getRecordComponents()) {
            String n = rc.getName().toLowerCase(Locale.ROOT);
            if (n.contains("email") || n.contains("phone") || n.contains("password") || n.contains("hash")
                    || n.contains("ntfy")) {
                offending.add(c.getSimpleName() + "." + rc.getName());
            }
            if (rc.getType() == User.class) {
                offending.add(c.getSimpleName() + "." + rc.getName() + " is a User entity");
            }
            collectSensitive(rc.getType(), seen, offending);
            Type g = rc.getGenericType();
            if (g instanceof ParameterizedType pt) {
                for (Type arg : pt.getActualTypeArguments()) {
                    if (arg instanceof Class<?> argClass) {
                        collectSensitive(argClass, seen, offending);
                    }
                }
            }
        }
    }
}
