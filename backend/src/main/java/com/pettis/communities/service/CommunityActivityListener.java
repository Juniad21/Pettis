// Hook that tells the messenger about joins and replies.
// Feature: Communities.
package com.pettis.communities.service;

import com.pettis.auth.model.User;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityPost;
import com.pettis.communities.model.CommunityThread;

/**
 * Optional hook for the notification bar: CommunityService and DiscussionService call it after a join or a reply.
 * Set with a setter so the services' constructors (and their unit tests) stay as they were. A failing listener never
 * breaks the request.
 */
public interface CommunityActivityListener {

    default void replyPosted(CommunityThread thread, CommunityPost reply, User author) {}

    default void memberJoined(Community community, User member) {}
}
