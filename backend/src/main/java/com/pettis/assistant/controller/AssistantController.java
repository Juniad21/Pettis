// Ask the AI assistant and read the chat history.
// Feature: AI Pet Assistant.
package com.pettis.assistant.controller;

import com.pettis.assistant.dto.AssistantDtos.*;
import com.pettis.assistant.service.AssistantService;
import com.pettis.auth.model.User;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** AI Pet Assistant (Stage 5). Login required; every call only sees the logged-in user's data. */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final AssistantService assistant;

    public AssistantController(AssistantService assistant) {
        this.assistant = assistant;
    }

    /** Whether Gemini is configured, and which model. Never returns the API key. */
    @GetMapping("/status")
    public AssistantStatus status() {
        return assistant.status();
    }

    @GetMapping("/history")
    public List<ChatMessageResponse> history(@AuthenticationPrincipal User user) {
        return assistant.history(user);
    }

    /** Always 200 with a reply (Gemini or offline tips); 404 if petId is not one of the user's pets. */
    @PostMapping("/chat")
    public ChatReply chat(@AuthenticationPrincipal User user, @Valid @RequestBody ChatRequest req) {
        return assistant.chat(user, req);
    }

    @DeleteMapping("/history")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearHistory(@AuthenticationPrincipal User user) {
        assistant.clearHistory(user);
    }
}
