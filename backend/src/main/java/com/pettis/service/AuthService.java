package com.pettis.service;

import com.pettis.config.AppProperties;
import com.pettis.dto.AuthDtos.*;
import com.pettis.exception.ApiException;
import com.pettis.exception.CareFieldException;
import com.pettis.model.AccountRole;
import com.pettis.model.ProviderType;
import com.pettis.model.ServiceProvider;
import com.pettis.model.User;
import com.pettis.model.VetProfile;
import com.pettis.repository.ServiceProviderRepository;
import com.pettis.repository.UserRepository;
import com.pettis.repository.VetProfileRepository;
import com.pettis.security.JwtService;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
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

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, AppProperties props,
                       VetProfileRepository vetProfiles, ServiceProviderRepository serviceProviders) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.vetProfiles = vetProfiles;
        this.serviceProviders = serviceProviders;
    }

    /** Owner registration is unchanged; a VET registration also creates its VetProfile in the same transaction. */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        AccountRole role = parseAccountType(req.accountType());
        if (role == AccountRole.VET) {
            checkVetFields(req);
        }
        ProviderType providerType = role == AccountRole.PROVIDER ? checkProviderFields(req) : null;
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
        users.save(user);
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
        return new AuthResponse(jwt.generate(email), toDto(user));
    }

    public AuthResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        User user = users.findByEmail(email)
                .filter(u -> encoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        return new AuthResponse(jwt.generate(email), toDto(user));
    }

    public UserDto toDto(User u) {
        return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getNtfyTopic(),
                props.ntfy().baseUrl() + "/" + u.getNtfyTopic(), u.effectiveRole().name(), providerTypeOf(u));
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
        throw new CareFieldException("accountType", "Account type must be OWNER, VET or PROVIDER");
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
