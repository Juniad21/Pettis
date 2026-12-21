// What volunteers may see about a pet, and a log of who looked.
// Feature: Volunteers, Rescue and Foster.
package com.pettis.rescue.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.storage.UploadUrls;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.rescue.dto.RescueDtos.*;
import com.pettis.rescue.exception.RescueFieldException;
import com.pettis.rescue.model.PetRescueConsent;
import com.pettis.rescue.model.RescueAccessLog;
import com.pettis.rescue.repository.PetRescueConsentRepository;
import com.pettis.rescue.repository.RescueAccessLogRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owner privacy controls for volunteer tag scans (Module 3, Pronoy): per-pet consent to share a medical summary with
 * volunteers (off by default) and the scan-access history of the owner's pets. The history shows the volunteer's
 * name only, never their email or phone.
 */
@Service
public class RescuePrivacyService {

    private final PetRepository pets;
    private final PetRescueConsentRepository consents;
    private final RescueAccessLogRepository accessLogs;

    public RescuePrivacyService(PetRepository pets, PetRescueConsentRepository consents,
                                RescueAccessLogRepository accessLogs) {
        this.pets = pets;
        this.consents = consents;
        this.accessLogs = accessLogs;
    }

    @Transactional(readOnly = true)
    public List<ConsentView> list(User user) {
        List<Pet> mine = pets.findByOwnerOrderByCreatedAtDesc(user);
        if (mine.isEmpty()) {
            return List.of();
        }
        Map<Long, PetRescueConsent> byPet = consents.findByPetIdIn(mine.stream().map(Pet::getId).toList()).stream()
                .collect(Collectors.toMap(PetRescueConsent::getPetId, Function.identity(), (a, b) -> a));
        return mine.stream().map(p -> toView(p, byPet.get(p.getId()))).toList();
    }

    // ===== IMPORTANT: privacy choice, the owner decides what volunteers may see =====
    @Transactional
    public ConsentView update(User user, Long petId, ConsentRequest req) {
        if (req == null || req.share() == null) {
            throw new RescueFieldException("share", "Say whether to share medical details");
        }
        Pet pet = pets.findByIdAndOwner(petId, user).orElseThrow(() -> ApiException.notFound("Pet not found"));
        PetRescueConsent c = consents.findByPetId(pet.getId()).orElseGet(() -> {
            PetRescueConsent created = new PetRescueConsent();
            created.setPetId(pet.getId());
            return created;
        });
        c.setOwner(user);
        c.setShareMedicalWithVolunteers(req.share());
        return toView(pet, consents.saveAndFlush(c));
    }

    @Transactional(readOnly = true)
    public Paged<AccessLogView> accessLog(User user, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        Map<Long, String> names = pets.findByOwnerOrderByCreatedAtDesc(user).stream()
                .collect(Collectors.toMap(Pet::getId, Pet::getName, (a, b) -> a));
        if (names.isEmpty()) {
            return new Paged<>(List.of(), pr.getPageNumber(), pr.getPageSize(), 0, 0);
        }
        Page<RescueAccessLog> found = accessLogs.findForPets(names.keySet(), pr);
        List<AccessLogView> items = found.getContent().stream().map(l -> new AccessLogView(l.getId(), l.getPetId(),
                names.get(l.getPetId()), l.getVolunteer().getFullName(), l.getCreatedAt(), l.isMedicalShown(),
                RescueSupport.round2(l.getLatitude()), RescueSupport.round2(l.getLongitude()))).toList();
        return new Paged<>(items, pr.getPageNumber(), pr.getPageSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    private static ConsentView toView(Pet p, PetRescueConsent c) {
        return new ConsentView(p.getId(), p.getName(), p.getSpecies(), UploadUrls.current(p.getPhotoUrl()),
                p.getTagCode(), c != null && c.isShareMedicalWithVolunteers(), c == null ? null : c.getUpdatedAt());
    }
}
