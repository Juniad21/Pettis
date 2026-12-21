// Direct message or group message.
// Feature: Messages and group chat.
package com.pettis.messaging.model;

/** Which message table a reaction points at: direct_messages or community_chat_messages. */
public enum ChatScope {
    DIRECT,
    COMMUNITY
}
