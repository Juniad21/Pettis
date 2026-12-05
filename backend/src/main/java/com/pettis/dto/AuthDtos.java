package com.pettis.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank(message = "Full name is required") @Size(max = 100) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email") String email,
            @Size(max = 30) String phone,
            @NotBlank(message = "Password is required")
                    @Size(min = 6, max = 72, message = "Password must be 6-72 characters") String password) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required") String email,
            @NotBlank(message = "Password is required") String password) {}

    public record UserDto(Long id, String fullName, String email, String phone, String ntfyTopic,
                          String ntfySubscribeUrl) {}

    public record AuthResponse(String token, UserDto user) {}
}
