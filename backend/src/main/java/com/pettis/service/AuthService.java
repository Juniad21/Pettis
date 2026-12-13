package com.pettis.service;

import com.pettis.config.AppProperties;
import com.pettis.dto.AuthDtos.*;
import com.pettis.exception.ApiException;
import com.pettis.exception.CareFieldException;
import com.pettis.model.AccountRole;
import com.pettis.model.User;
import com.pettis.model.VetProfile;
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

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, AppProperties props,
                       VetProfileRepository vetProfiles) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.vetProfiles = vetProfiles;
    }

    /** Owner registration is unchanged; a VET registration also creates its VetProfile in the same transaction. */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        AccountRole role = parseAccountType(req.accountType());
        if (role == AccountRole.VET) {
            checkVetFields(req);
        }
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
        users.save(user);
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
                props.ntfy().baseUrl() + "/" + u.getNtfyTopic(), u.effectiveRole().name());
    }

    private static AccountRole parseAccountType(String type) {
        if (type == null || type.isBlank() || type.trim().equalsIgnoreCase("OWNER")) {
            return AccountRole.OWNER;
        }
        if (type.trim().equalsIgnoreCase("VET")) {
            return AccountRole.VET;
        }
        throw new CareFieldException("accountType", "Account type must be OWNER or VET");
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
