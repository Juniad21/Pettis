// Shapes for pet profiles and the public pet page.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class PetDtos {
    private PetDtos() {}

    // What the browser sends. The annotations are the validation; the message is shown under the input.
    // MODIFY: add a new field at the end, for example:  , @Size(max = 40) String color
    //   DemoDataSeeder and DemoActivitySeeder also call new PetRequest(...), so add a null there or it will not compile.
    public record PetRequest(
            @NotBlank(message = "Pet name is required") @Size(max = 60) String name,
            @NotBlank(message = "Species is required") @Size(max = 40) String species,
            @Size(max = 60) String breed,
            @NotNull(message = "Age is required") @Min(value = 0, message = "Age cannot be negative")
                    @Max(value = 40, message = "Age looks too high") Integer ageYears,
            @Size(max = 600) String photoUrl,
            @NotBlank(message = "Owner name is required") @Size(max = 100) String ownerName,
            @NotBlank(message = "Owner phone is required") @Size(min = 5, max = 30, message = "Enter a valid phone number")
                    String ownerPhone,
            @Size(max = 1000) String careNotes,
            Boolean alertsEnabled) {}

    // What the browser gets back. MODIFY: a new field also needs its value in PetService.toResponse, in the same order.
    public record PetResponse(
            Long id, String name, String species, String breed, Integer ageYears, String photoUrl,
            String ownerName, String ownerPhone, String careNotes, boolean alertsEnabled,
            String tagCode, String publicUrl, String qrUrl, long scanCount, Instant lastScanAt,
            Instant createdAt) {}

    /** What a finder sees after scanning. Contains no account data (no email, no ntfy topic). */
    public record PublicPetResponse(
            String name, String species, String breed, Integer ageYears, String photoUrl,
            String tagCode, String ownerName, String ownerPhone, String careNotes,
            boolean alertsEnabled) {}

    public record PhotoResponse(String url) {}
}
