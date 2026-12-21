// Shapes for styles and pictures.
// Feature: AI Pet Images.
package com.pettis.aistudio.dto;

import java.time.Instant;
import java.util.List;

/** AI Pet Studio (Module 3, Moune). */
public final class AiStudioDtos {
    private AiStudioDtos() {}

    public record StyleView(String id, String label, String emoji, String description, boolean requiresPrompt) {}

    public record AiImageView(Long id, Long petId, String style, String styleLabel, String userPrompt,
                              String sourceImageUrl, String resultUrl, String model, Instant createdAt) {}

    public record AiImagePage(List<AiImageView> items, int page, int size, long totalElements, int totalPages) {}

    /** retryAfterSeconds is 0 when a generation is allowed right now. */
    public record QuotaView(boolean configured, int hourlyLimit, int hourlyRemaining, int dailyLimit,
                            int dailyRemaining, long retryAfterSeconds, int maxPromptLength, long maxPhotoBytes) {}
}
