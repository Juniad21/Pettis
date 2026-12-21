// Register, log in and change account settings.
// Feature: Accounts and login.
package com.pettis.auth.controller;

import com.pettis.auth.dto.AuthDtos.*;
import com.pettis.auth.model.User;
import com.pettis.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal User user) {
        return auth.toDto(user);
    }

    /** Switches "email me about updates" on or off. */
    @PatchMapping("/me/settings")
    public UserDto settings(@AuthenticationPrincipal User user, @RequestBody SettingsRequest req) {
        return auth.updateSettings(user, req);
    }
}
