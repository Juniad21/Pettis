// Text, photo, video or sticker.
// Feature: Messages and group chat.
package com.pettis.messaging.model;

/** Kind of a chat message (direct or community group chat). Rows created before this column existed are TEXT. */
public enum ChatMessageType {
    TEXT,
    STICKER,
    IMAGE,
    VIDEO;

    /** Null (old rows) counts as TEXT. */
    public static ChatMessageType orText(ChatMessageType t) {
        return t == null ? TEXT : t;
    }
}
