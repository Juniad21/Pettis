// Sends live updates and notifications for community events.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.auth.model.User;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityPost;
import com.pettis.communities.model.CommunityThread;
import com.pettis.communities.service.CommunityActivityListener;
import com.pettis.communities.service.CommunityService;
import com.pettis.communities.service.DiscussionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Plugs the messenger into CommunityService and DiscussionService through their optional listener setter: a new
 * member starts with the group chat read and the owner is notified; a reply notifies the thread starter.
 */
@Component
public class CommunityActivityHub implements CommunityActivityListener {

    private static final Logger log = LoggerFactory.getLogger(CommunityActivityHub.class);

    private final ChatRealtime realtime;
    private final ChatReadMarkers markers;

    public CommunityActivityHub(ChatRealtime realtime, ChatReadMarkers markers) {
        this.realtime = realtime;
        this.markers = markers;
    }

    @Autowired
    void register(CommunityService communities, DiscussionService discussions) {
        communities.setActivityListener(this);
        discussions.setActivityListener(this);
    }

    @Override
    public void replyPosted(CommunityThread thread, CommunityPost reply, User author) {
        realtime.replyPosted(thread, reply, author);
    }

    @Override
    public void memberJoined(Community community, User member) {
        try {
            markers.markAllRead(community.getId(), member.getId());
        } catch (RuntimeException e) {
            log.warn("Could not set the chat read marker: {}", e.getClass().getSimpleName());
        }
        realtime.memberJoined(community, member);
    }
}
