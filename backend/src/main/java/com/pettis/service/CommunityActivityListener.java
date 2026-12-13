package com.pettis.service;

import com.pettis.model.Community;
import com.pettis.model.CommunityPost;
import com.pettis.model.CommunityThread;
import com.pettis.model.User;

/**
 * Optional hook for the notification bar: CommunityService and DiscussionService call it after a join or a reply.
 * Set with a setter so the services' constructors (and their unit tests) stay as they were. A failing listener never
 * breaks the request.
 */
public interface CommunityActivityListener {

    default void replyPosted(CommunityThread thread, CommunityPost reply, User author) {}

    default void memberJoined(Community community, User member) {}
}
