// Pet profiles; only the owner can see or change them.
// Feature: Smart Pet ID and scan alerts.
// FLOW: PetController calls a method here -> PetRepository reads or saves a Pet -> toResponse makes the DTO.
package com.pettis.petid.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.storage.UploadUrls;
import com.pettis.petid.dto.PetDtos.*;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import com.pettis.petid.repository.PetRepository;
import com.pettis.petid.repository.ScanAlertRepository;
import java.security.SecureRandom;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PetService {

    // No 0/O/1/I so codes are easy to read off a collar tag
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PetRepository pets;
    private final ScanAlertRepository alerts;
    private final AppProperties props;

    public PetService(PetRepository pets, ScanAlertRepository alerts, AppProperties props) {
        this.pets = pets;
        this.alerts = alerts;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public List<PetResponse> list(User owner) {
        return pets.findByOwnerOrderByCreatedAtDesc(owner).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PetResponse get(User owner, Long id) {
        return toResponse(find(owner, id));
    }

    // New pet: set the owner and a fresh tag code, copy the form values, save (SQL INSERT).
    @Transactional
    public PetResponse create(User owner, PetRequest req) {
        Pet pet = new Pet();
        pet.setOwner(owner);
        pet.setTagCode(generateUniqueTagCode());
        apply(pet, req);
        return toResponse(pets.save(pet));
    }

    // Edit: find checks the owner first, then the same copy step and save (SQL UPDATE).
    @Transactional
    public PetResponse update(User owner, Long id, PetRequest req) {
        Pet pet = find(owner, id);
        apply(pet, req);
        return toResponse(pets.save(pet));
    }

    @Transactional
    public void delete(User owner, Long id) {
        pets.delete(find(owner, id));
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    public Pet find(User owner, Long id) {
        return pets.findByIdAndOwner(id, owner).orElseThrow(() -> ApiException.notFound("Pet not found"));
    }

    // Request DTO -> entity, used by create and update. MODIFY: a new field is one line:  pet.setColor(blankToNull(req.color()));
    private void apply(Pet pet, PetRequest req) {
        pet.setName(req.name().trim());
        pet.setSpecies(req.species().trim());
        pet.setBreed(blankToNull(req.breed()));
        pet.setAgeYears(req.ageYears());
        pet.setPhotoUrl(blankToNull(req.photoUrl()));
        pet.setOwnerName(req.ownerName().trim());
        pet.setOwnerPhone(req.ownerPhone().trim());
        pet.setCareNotes(blankToNull(req.careNotes()));
        pet.setAlertsEnabled(req.alertsEnabled() == null || req.alertsEnabled());
    }

    // Entity -> response DTO. MODIFY: pass a new value (p.getColor()) in the same position as in PetResponse.
    private PetResponse toResponse(Pet p) {
        long count = alerts.countByPet(p);
        var last = alerts.findFirstByPetOrderByScannedAtDesc(p).map(ScanAlert::getScannedAt).orElse(null);
        return new PetResponse(p.getId(), p.getName(), p.getSpecies(), p.getBreed(), p.getAgeYears(),
                UploadUrls.current(p.getPhotoUrl()), p.getOwnerName(), p.getOwnerPhone(), p.getCareNotes(), p.isAlertsEnabled(),
                p.getTagCode(), publicUrl(p.getTagCode()),
                PublicLinks.mediaBase(props) + "/api/public/pets/" + p.getTagCode() + "/qr",
                count, last, p.getCreatedAt());
    }

    /** The absolute address inside the QR code. */
    public String publicUrl(String tagCode) {
        return PublicLinks.petPage(props, tagCode);
    }

    // Makes a code like PET-7K2MNG and tries again if a pet already has it.
    private String generateUniqueTagCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder("PET-");
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            code = sb.toString();
        } while (pets.existsByTagCode(code));
        return code;
    }

    // MODIFY: a new method is repository -> toResponse -> return:
    //   @Transactional(readOnly = true)
    //   public List<PetResponse> listBySpecies(User owner, String species) {
    //       return pets.findByOwnerAndSpeciesIgnoreCase(owner, species).stream().map(this::toResponse).toList();
    //   }
    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
