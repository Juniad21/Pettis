// Rules shared by direct and group chat.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.auth.model.User;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.service.CommunitySupport;
import com.pettis.messaging.dto.MessagingDtos.ReactionSummary;
import com.pettis.messaging.dto.MessagingDtos.SendMessageRequest;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.messaging.model.ChatScope;
import com.pettis.messaging.repository.MessageReactionRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Rules shared by direct and community chat: message content, previews, reactions and @mentions. */
public final class ChatSupport {
    private ChatSupport() {}

    /** The reactions offered under a message. */
    public static final List<String> REACTIONS = List.of("\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDC3E");
    public static final String REMOVED_TEXT = "This message was removed";
    public static final int CAPTION_MAX = 1000;

    /** Validated content of a new message. body is never null ("" for stickers and media without caption). */
    public record Content(ChatMessageType type, String body, String stickerKey, String mediaUrl, String mediaPublicId,
                          Integer mediaWidth, Integer mediaHeight) {}

    /**
     * Checks the request the same way for direct and group chat: text needs words; a sticker must be one of the
     * built-in keys; a photo or video must be a file this server stored. Fields that do not belong to the type are
     * ignored (a sticker never carries text or media).
     */
    public static Content validate(SendMessageRequest req, ChatMediaService media) {
        ChatMessageType type = req.typeOrText();
        String body = req.body() == null ? "" : req.body().trim();
        if (body.length() > CAPTION_MAX) {
            throw new CommunityFieldException("body", "Message must be at most " + CAPTION_MAX + " characters");
        }
        return switch (type) {
            case TEXT -> {
                if (body.isEmpty()) {
                    throw new CommunityFieldException("body", "Message cannot be empty");
                }
                yield new Content(type, body, null, null, null, null, null);
            }
            case STICKER -> {
                if (!StickerCatalog.isKnown(req.stickerKey())) {
                    throw new CommunityFieldException("stickerKey", "Unknown sticker");
                }
                yield new Content(type, "", req.stickerKey(), null, null, null, null);
            }
            case IMAGE, VIDEO -> {
                if (req.mediaUrl() == null || req.mediaUrl().isBlank()) {
                    throw new CommunityFieldException("mediaUrl", "Attach a photo or video first");
                }
                media.checkStoredUrl(type, req.mediaUrl(), req.mediaPublicId());
                String publicId = req.mediaPublicId() == null || req.mediaPublicId().isBlank()
                        ? null : req.mediaPublicId().trim();
                yield new Content(type, body, null, req.mediaUrl().trim(), publicId, dimension(req.mediaWidth()),
                        dimension(req.mediaHeight()));
            }
        };
    }

    private static Integer dimension(Integer v) {
        return v == null || v < 1 || v > 20000 ? null : v;
    }

    /** One line for lists, notifications and reply quotes. */
    public static String preview(ChatMessageType type, String body, boolean deleted, int n) {
        if (deleted) {
            return REMOVED_TEXT;
        }
        String caption = body == null || body.isBlank() ? null : CommunitySupport.preview(body, n);
        return switch (ChatMessageType.orText(type)) {
            case TEXT -> caption == null ? "" : caption;
            case STICKER -> "Sticker";
            case IMAGE -> caption == null ? "Photo" : "Photo: " + caption;
            case VIDEO -> caption == null ? "Video" : "Video: " + caption;
        };
    }

    /** The allowed emoji, or a field error. */
    public static String requireReaction(String emoji) {
        String e = emoji == null ? "" : emoji.trim();
        if (!REACTIONS.contains(e)) {
            throw new CommunityFieldException("emoji", "Choose one of " + String.join(" ", REACTIONS));
        }
        return e;
    }

    /** Reaction summaries per message id, emoji in the order they were first used. */
    public static Map<Long, List<ReactionSummary>> reactions(MessageReactionRepository repo, ChatScope scope,
                                                             Collection<Long> ids, Long viewerId) {
        Map<Long, List<ReactionSummary>> out = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        Map<Long, Map<String, List<Long>>> grouped = new LinkedHashMap<>();
        for (Object[] row : repo.findRows(scope, ids)) {
            grouped.computeIfAbsent((Long) row[0], k -> new LinkedHashMap<>())
                    .computeIfAbsent((String) row[1], k -> new ArrayList<>()).add((Long) row[2]);
        }
        grouped.forEach((messageId, byEmoji) -> out.put(messageId, byEmoji.entrySet().stream()
                .map(e -> new ReactionSummary(e.getKey(), e.getValue().size(),
                        viewerId != null && e.getValue().contains(viewerId), List.copyOf(e.getValue())))
                .toList()));
        return out;
    }

    /**
     * Users mentioned as "@Display Name" (case does not matter, longest names first so "@Anik Paul" is not taken
     * for "@Anik"). The author is never mentioned.
     */
    public static Set<Long> mentioned(String body, Collection<User> candidates, Long authorId) {
        Set<Long> out = new LinkedHashSet<>();
        if (body == null || !body.contains("@")) {
            return out;
        }
        String text = body.toLowerCase(Locale.ROOT);
        List<User> byLength = candidates.stream()
                .filter(u -> u.getFullName() != null && !u.getFullName().isBlank())
                .sorted((a, b) -> b.getFullName().length() - a.getFullName().length())
                .toList();
        for (User u : byLength) {
            if (Objects.equals(u.getId(), authorId)) {
                continue;
            }
            String needle = "@" + u.getFullName().trim().toLowerCase(Locale.ROOT);
            int at = text.indexOf(needle);
            while (at >= 0) {
                int end = at + needle.length();
                boolean boundary = end >= text.length() || !Character.isLetterOrDigit(text.charAt(end));
                if (boundary) {
                    out.add(u.getId());
                    break;
                }
                at = text.indexOf(needle, at + 1);
            }
        }
        return out;
    }
}
