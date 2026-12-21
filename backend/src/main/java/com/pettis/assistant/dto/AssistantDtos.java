// Shapes for questions and answers.
// Feature: AI Pet Assistant.
package com.pettis.assistant.dto;

import com.pettis.assistant.model.ChatRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class AssistantDtos {
    private AssistantDtos() {}

    /** petId is optional: null means "all my pets". */
    public record ChatRequest(
            @NotBlank(message = "Please type a question")
                    @Size(max = 1000, message = "Question must be at most 1000 characters") String message,
            Long petId) {}

    /** fallback is true when the reply came from the built-in offline tips. */
    public record ChatMessageResponse(
            Long id, ChatRole role, String content, Long petId, String petName, boolean fallback,
            Instant createdAt) {}

    public record ChatReply(ChatMessageResponse userMessage, ChatMessageResponse reply) {}

    /** Never includes the API key. */
    public record AssistantStatus(boolean aiConfigured, String model) {}
}
