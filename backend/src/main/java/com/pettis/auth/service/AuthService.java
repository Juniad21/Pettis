// Creates accounts, checks passwords and saves settings.
// Feature: Accounts and login.
package com.pettis.auth.service;

import com.pettis.auth.dto.AuthDtos.*;
import com.pettis.auth.model.AccountRole;
import com.pettis.auth.model.User;
import com.pettis.auth.repository.UserRepository;
import com.pettis.bookings.model.ProviderType;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.bookings.repository.ServiceProviderRepository;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.security.JwtService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.rescue.model.VolunteerProfile;
import com.pettis.rescue.model.VolunteerSkill;
import com.pettis.rescue.repository.VolunteerProfileRepository;
import com.pettis.rescue.service.VolunteerService;
import com.pettis.televet.model.VetProfile;
import com.pettis.televet.repository.VetProfileRepository;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AppProperties props;
    private final VetProfileRepository vetProfiles;
    private final ServiceProviderRepository serviceProviders;
    private final VolunteerProfileRepository volunteerProfiles;
    private NotificationCenter notifications;

    @Autowired(required = false)
    public void setNotifications(NotificationCenter notifications) {
        this.notifications = notifications;
    }

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, AppProperties props,
                       VetProfileRepository vetProfiles, ServiceProviderRepository serviceProviders,
                       VolunteerProfileRepository volunteerProfiles) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.vetProfiles = vetProfiles;
        this.serviceProviders = serviceProviders;
        this.volunteerProfiles = volunteerProfiles;
    }

    /**
     * Owner registration is unchanged; a VET registration also creates its VetProfile, and a VOLUNTEER registration
     * its VolunteerProfile, in the same transaction.
     */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        AccountRole role = parseAccountType(req.accountType());
        if (role == AccountRole.VET) {
            checkVetFields(req);
        }
        ProviderType providerType = role == AccountRole.PROVIDER ? checkProviderFields(req) : null;
        Set<VolunteerSkill> volunteerSkills = role == AccountRole.VOLUNTEER ? checkVolunteerFields(req) : null;
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPhone(req.phone() == null || req.phone().isBlank() ? null : req.phone().trim());
        user.setPasswordHash(encoder.encode(req.password()));
        user.setNtfyTopic(generateUniqueTopic());
        if (role == AccountRole.VET) {
            user.setRole(AccountRole.VET);
        }
        if (role == AccountRole.PROVIDER) {
            user.setRole(AccountRole.PROVIDER);
        }
        if (role == AccountRole.VOLUNTEER) {
            user.setRole(AccountRole.VOLUNTEER);
        }
        users.save(user);
        if (role == AccountRole.VOLUNTEER) {
            VolunteerProfile volunteer = new VolunteerProfile();
            volunteer.setUser(user);
            volunteer.setCity(req.city().trim());
            volunteer.setArea(blankToNull(req.area()));
            volunteer.setPhone(user.getPhone());
            volunteer.getSkills().addAll(volunteerSkills);
            volunteer.setHasVehicle(Boolean.TRUE.equals(req.hasVehicle()));
            volunteer.setCanFoster(Boolean.TRUE.equals(req.canFoster()));
            volunteer.setFosterCapacity(Boolean.TRUE.equals(req.canFoster()) ? 1 : 0);
            volunteerProfiles.save(volunteer);
        }
        if (role == AccountRole.PROVIDER) {
            ServiceProvider provider = new ServiceProvider();
            provider.setUser(user);
            provider.setType(providerType);
            provider.setBusinessName(req.businessName().trim());
            provider.setCity(req.city().trim());
            provider.setAddress(blankToNull(req.address()));
            provider.setPhone(user.getPhone());
            serviceProviders.save(provider);
        }
        if (role == AccountRole.VET) {
            VetProfile profile = new VetProfile();
            profile.setUser(user);
            profile.setLicenseNumber(req.licenseNumber().trim());
            profile.setClinicName(req.clinicName().trim());
            profile.setSpecialization(blankToNull(req.specialization()));
            profile.setExperienceYears(req.experienceYears());
            vetProfiles.save(profile);
        }
        if (notifications != null) {
            String home = switch (role) {
                case VET -> "/vet/dashboard";
                case PROVIDER -> "/provider/dashboard";
                case VOLUNTEER -> "/volunteer/dashboard";
                default -> "/dashboard";
            };
            NotificationCenter.afterCommit(() -> notifications.notify(user, NotificationType.WELCOME,
                    "Welcome to Pettis", "Your account is ready. Open your dashboard to get started.", home));
        }
        return new AuthResponse(jwt.generate(email), toDto(user));
    }

    // ===== IMPORTANT: security check, compares the password with its stored hash =====
    public AuthResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        User user = users.findByEmail(email)
                .filter(u -> encoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        return new AuthResponse(jwt.generate(email), toDto(user));
    }

    @Transactional
    public UserDto updateSettings(User user, SettingsRequest req) {
        User u = users.findById(user.getId()).orElseThrow(() -> ApiException.notFound("Account not found"));
        if (req != null && req.emailNotifications() != null) {
            u.setEmailNotifications(req.emailNotifications());
        }
        return toDto(users.save(u));
    }

    public UserDto toDto(User u) {
        return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getNtfyTopic(),
                props.ntfy().baseUrl() + "/" + u.getNtfyTopic(), u.effectiveRole().name(), providerTypeOf(u),
                u.wantsEmails());
    }

    /** The business type of a PROVIDER account, null for everyone else. */
    private String providerTypeOf(User u) {
        if (u.getRole() != AccountRole.PROVIDER || u.getId() == null) {
            return null;
        }
        return serviceProviders.findByUserId(u.getId()).map(p -> p.getType().name()).orElse(null);
    }

    private static AccountRole parseAccountType(String type) {
        if (type == null || type.isBlank() || type.trim().equalsIgnoreCase("OWNER")) {
            return AccountRole.OWNER;
        }
        if (type.trim().equalsIgnoreCase("VET")) {
            return AccountRole.VET;
        }
        if (type.trim().equalsIgnoreCase("PROVIDER")) {
            return AccountRole.PROVIDER;
        }
        if (type.trim().equalsIgnoreCase("VOLUNTEER")) {
            return AccountRole.VOLUNTEER;
        }
        throw new CareFieldException("accountType", "Account type must be OWNER, VET, PROVIDER or VOLUNTEER");
    }

    /** Checks the VOLUNTEER registration fields (city and at least one skill) and returns the skills. */
    private static Set<VolunteerSkill> checkVolunteerFields(RegisterRequest req) {
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.city() == null || req.city().isBlank()) {
            problems.put("city", "City is required for volunteer accounts");
        }
        Set<VolunteerSkill> skills = VolunteerService.parseSkills(req.skills(), problems);
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        return skills;
    }

    /** Checks the PROVIDER registration fields and returns the business type. */
    private static ProviderType checkProviderFields(RegisterRequest req) {
        Map<String, String> problems = new LinkedHashMap<>();
        ProviderType type = null;
        if (req.providerType() == null || req.providerType().isBlank()) {
            problems.put("providerType", "Choose what kind of service you provide");
        } else {
            try {
                type = ProviderType.valueOf(req.providerType().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                problems.put("providerType", "Provider type must be VET_CLINIC, GROOMING, TRAINING or TRANSPORT");
            }
        }
        if (req.businessName() == null || req.businessName().isBlank()) {
            problems.put("businessName", "Business name is required for provider accounts");
        } else if (req.businessName().trim().length() < 2) {
            problems.put("businessName", "Business name must be at least 2 characters");
        }
        if (req.city() == null || req.city().isBlank()) {
            problems.put("city", "City is required for provider accounts");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        return type;
    }

    private static void checkVetFields(RegisterRequest req) {
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.licenseNumber() == null || req.licenseNumber().isBlank()) {
            problems.put("licenseNumber", "License number is required for vet accounts");
        }
        if (req.clinicName() == null || req.clinicName().isBlank()) {
            problems.put("clinicName", "Clinic name is required for vet accounts");
        }
        if (req.experienceYears() != null && (req.experienceYears() < 0 || req.experienceYears() > 60)) {
            problems.put("experienceYears", "Experience must be between 0 and 60 years");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private String generateUniqueTopic() {
        String topic;
        do {
            StringBuilder sb = new StringBuilder("pettis-");
            for (int i = 0; i < 14; i++) {
                sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            topic = sb.toString();
        } while (users.existsByNtfyTopic(topic));
        return topic;
    }
}
