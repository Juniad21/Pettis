// Request and response shapes for accounts.
// Feature: Accounts and login.
package com.pettis.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class AuthDtos {
    private AuthDtos() {}

    /**
     * accountType is optional ("OWNER" by default, "VET" or "PROVIDER"). The vet fields are only read for VET and
     * are checked in AuthService (licenseNumber and clinicName are required there). The provider fields
     * (providerType, businessName, city, address; phone doubles as the business phone) are only read for PROVIDER.
     * "VOLUNTEER" (Module 3, Pronoy) reads city (required), area, phone, skills (at least one), hasVehicle and
     * canFoster, and creates a VolunteerProfile in the same transaction.
     */
    public record RegisterRequest(
            @NotBlank(message = "Full name is required") @Size(max = 100) String fullName,
            @NotBlank(message = "Email is required") @Email(message = "Enter a valid email") String email,
            @Size(max = 30) String phone,
            @NotBlank(message = "Password is required")
                    @Size(min = 6, max = 72, message = "Password must be 6-72 characters") String password,
            String accountType,
            @Size(max = 60, message = "License number must be at most 60 characters") String licenseNumber,
            @Size(max = 120, message = "Clinic name must be at most 120 characters") String clinicName,
            @Size(max = 80, message = "Specialization must be at most 80 characters") String specialization,
            Integer experienceYears,
            String providerType,
            @Size(max = 120, message = "Business name must be at most 120 characters") String businessName,
            @Size(max = 80, message = "City must be at most 80 characters") String city,
            @Size(max = 250, message = "Address must be at most 250 characters") String address,
            @Size(max = 80, message = "Area must be at most 80 characters") String area,
            List<String> skills,
            Boolean hasVehicle,
            Boolean canFoster) {

        /** Owner registration (the shape used before Module 3, e.g. by the demo seeder). */
        public RegisterRequest(String fullName, String email, String phone, String password) {
            this(fullName, email, phone, password, null, null, null, null, null, null, null, null, null);
        }

        /** The shape used before volunteer accounts (Module 3, Pronoy) existed. */
        public RegisterRequest(String fullName, String email, String phone, String password, String accountType,
                               String licenseNumber, String clinicName, String specialization,
                               Integer experienceYears, String providerType, String businessName, String city,
                               String address) {
            this(fullName, email, phone, password, accountType, licenseNumber, clinicName, specialization,
                    experienceYears, providerType, businessName, city, address, null, null, null, null);
        }
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required") String email,
            @NotBlank(message = "Password is required") String password) {}

    /** role is "OWNER", "VET", "PROVIDER" or "VOLUNTEER". providerType is set only for PROVIDER accounts. */
    public record UserDto(Long id, String fullName, String email, String phone, String ntfyTopic,
                          String ntfySubscribeUrl, String role, String providerType, boolean emailNotifications) {}

    /** The settings page. Null keeps the current value. */
    public record SettingsRequest(Boolean emailNotifications) {}

    public record AuthResponse(String token, UserDto user) {}
}
