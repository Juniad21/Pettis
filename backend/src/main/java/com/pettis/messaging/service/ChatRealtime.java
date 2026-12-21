// Sends a saved message live and creates its notifications.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.auth.model.User;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityPost;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityThread;
import com.pettis.communities.repository.CommunityMemberRepository;
import com.pettis.communities.service.CommunitySupport;
import com.pettis.messaging.dto.ChatDtos.ReadEvent;
import com.pettis.messaging.dto.ChatDtos.RealtimeEvent;
import com.pettis.messaging.dto.ChatDtos.RoomMessageView;
import com.pettis.messaging.dto.ChatDtos.TypingEvent;
import com.pettis.messaging.dto.MessagingDtos.MessageView;
import com.pettis.messaging.model.CommunityChatMessage;
import com.pettis.messaging.model.DirectConversation;
import com.pettis.notifications.model.NotificationType;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * What happens around a chat message once it is saved: live pushes (StompRealtimeGateway, after commit) and the
 * notification bar rules.
 * <ul>
 *   <li>Direct message: pushed to both people; the recipient gets a "MESSAGE" notification unless they have that
 *       chat open (aggregated per conversation: "3 new messages from Anik Paul").</li>
 *   <li>Community chat: broadcast on /topic/community.{id}; members who are offline or not in that room get one
 *       aggregated "COMMUNITY_MESSAGE" notification per room until they read it ("5 new messages in ...").
 *       A member named as "@Display Name" gets a "MENTION" notification instead.</li>
 *   <li>A reply in a thread notifies its starter ("NEW_REPLY"); a new member notifies the community owner
 *       ("MEMBER_JOINED").</li>
 * </ul>
 * Notifications are created after the message is committed, each in its own transaction, so a notification problem
 * can never undo a message. No ntfy push is sent: the existing ntfy NotificationService was never used for direct
 * messages, and the brief asked not to add new ntfy traffic.
 */
@Component
public class ChatRealtime {

    private static final Logger log = LoggerFactory.getLogger(ChatRealtime.class);

    private final RealtimeGateway gateway;
    private final PresenceService presence;
    private final NotificationCenter notifications;
    private final CommunityMemberRepository members;

    public ChatRealtime(RealtimeGateway gateway, PresenceService presence, NotificationCenter notifications,
                        CommunityMemberRepository members) {
        this.gateway = gateway;
        this.presence = presence;
        this.notifications = notifications;
        this.members = members;
    }

    public PresenceService presence() {
        return presence;
    }

    public NotificationCenter notifications() {
        return notifications;
    }

    // ---------- direct messages ----------

    public void directMessage(DirectConversation c, User sender, User recipient, Function<User, MessageView> viewFor,
                              String preview) {
        gateway.toUser(sender.getId(), RealtimeGateway.QUEUE_MESSAGES, new RealtimeEvent("dm.message", viewFor.apply(sender)));
        gateway.toUser(recipient.getId(), RealtimeGateway.QUEUE_MESSAGES,
                new RealtimeEvent("dm.message", viewFor.apply(recipient)));
        if (!presence.isViewing(recipient.getId(), PresenceService.DM, c.getId())) {
            String name = sender.getFullName();
            afterCommit(() -> notifications.notifyGrouped(recipient, NotificationType.MESSAGE, dmGroup(c.getId()),
                    n -> n == 1 ? "New message from " + name : n + " new messages from " + name,
                    preview, "/communities/messages?c=" + c.getId()));
        }
    }

    public void directUpdate(User a, User b, Function<User, MessageView> viewFor) {
        gateway.toUser(a.getId(), RealtimeGateway.QUEUE_MESSAGES, new RealtimeEvent("dm.update", viewFor.apply(a)));
        gateway.toUser(b.getId(), RealtimeGateway.QUEUE_MESSAGES, new RealtimeEvent("dm.update", viewFor.apply(b)));
    }

    /** The reader opened the chat: the other person sees "Seen"; the reader's grouped notification is read. */
    public void directRead(DirectConversation c, User reader, User other, Instant readAt) {
        gateway.toUser(other.getId(), RealtimeGateway.QUEUE_MESSAGES,
                new RealtimeEvent("dm.read", new ReadEvent(c.getId(), reader.getId(), readAt)));
        afterCommit(() -> notifications.markGroupRead(reader.getId(), dmGroup(c.getId())));
    }

    public void directTyping(DirectConversation c, User typist, User other, boolean typing) {
        gateway.toUser(other.getId(), RealtimeGateway.QUEUE_MESSAGES, new RealtimeEvent("dm.typing",
                new TypingEvent(PresenceService.DM, c.getId(), CommunitySupport.userRef(typist), typing)));
    }

    // ---------- community chat ----------

    // ===== IMPORTANT: notification fan-out, live message plus bells for members who are away =====
    public void roomMessage(Community community, CommunityChatMessage m, RoomMessageView view, String preview) {
        gateway.toRoom(community.getId(), new RealtimeEvent("room.message", view));
        Long communityId = community.getId();
        String roomName = community.getName();
        User sender = m.getSender();
        String body = m.getBody();
        afterCommit(() -> {
            List<CommunityMember> list = members.findMembers(communityId);
            Set<Long> mentioned = ChatSupport.mentioned(body, list.stream().map(CommunityMember::getUser).toList(),
                    sender.getId());
            String link = "/communities/messages?room=" + communityId;
            for (CommunityMember member : list) {
                User u = member.getUser();
                if (u.getId().equals(sender.getId()) || presence.isViewing(u.getId(), PresenceService.ROOM, communityId)) {
                    continue;
                }
                safely(() -> {
                    if (mentioned.contains(u.getId())) {
                        notifications.notify(u, NotificationType.MENTION,
                                sender.getFullName() + " mentioned you in " + roomName, preview, link);
                    } else {
                        notifications.notifyGrouped(u, NotificationType.COMMUNITY_MESSAGE, roomGroup(communityId),
                                n -> n == 1 ? "1 new message in " + roomName : n + " new messages in " + roomName,
                                sender.getFullName() + ": " + preview, link);
                    }
                });
            }
        });
    }

    public void roomUpdate(Long communityId, RoomMessageView view) {
        gateway.toRoom(communityId, new RealtimeEvent("room.update", view));
    }

    public void roomRead(Long communityId, Long readerId) {
        afterCommit(() -> notifications.markGroupRead(readerId, roomGroup(communityId)));
    }

    public void roomTyping(Long communityId, User typist, boolean typing) {
        gateway.toRoom(communityId, new RealtimeEvent("room.typing",
                new TypingEvent(PresenceService.ROOM, communityId, CommunitySupport.userRef(typist), typing)));
    }

    // ---------- discussions and members (called by CommunityActivityHub) ----------

    public void replyPosted(CommunityThread thread, CommunityPost reply, User author) {
        User starter = thread.getAuthor();
        if (starter == null || starter.getId().equals(author.getId())) {
            return;
        }
        String title = author.getFullName() + " replied to \"" + CommunitySupport.preview(thread.getTitle(), 60) + "\"";
        String preview = CommunitySupport.preview(reply.getBody(), 120);
        String link = "/communities/threads/" + thread.getId();
        afterCommit(() -> notifications.notify(starter, NotificationType.NEW_REPLY, title, preview, link));
    }

    public void memberJoined(Community community, User member) {
        Long communityId = community.getId();
        String name = community.getName();
        afterCommit(() -> {
            for (CommunityMember m : members.findMembers(communityId)) {
                if (m.getRole() == CommunityRole.OWNER && !m.getUser().getId().equals(member.getId())) {
                    User owner = m.getUser();
                    safely(() -> notifications.notify(owner, NotificationType.MEMBER_JOINED,
                            member.getFullName() + " joined " + name, "Say hello in the group chat.",
                            "/communities/" + communityId));
                }
            }
        });
    }

    // ---------- helpers ----------

    public static String dmGroup(Long conversationId) {
        return "dm:" + conversationId;
    }

    public static String roomGroup(Long communityId) {
        return "room:" + communityId;
    }

    /**
     * Runs after the current transaction commits (immediately when there is none, as in unit tests). The
     * notification methods use REQUIRES_NEW, as Spring requires for work done in afterCommit.
     */
    static void afterCommit(Runnable work) {
        Runnable safe = () -> safely(work);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safe.run();
                }
            });
        } else {
            safe.run();
        }
    }

    private static void safely(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.warn("Notification step failed: {}", e.getClass().getSimpleName());
        }
    }
}
