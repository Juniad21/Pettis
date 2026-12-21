// Shapes for photo matching.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/** None of these ever carries an email, a phone number or an exact address. */
public final class PetMatchDtos {
    private PetMatchDtos() {}

    /** The form fields of a photo search, still as text: the service checks them and names the wrong field. */
    public record MatchForm(MultipartFile photo, String speciesHint, String latitude, String longitude, String area,
                            List<String> colors, String pattern) {}

    /** TEXT_ONLY: the photo could not be read, so only the details the person chose were used. */
    public enum AnalysisMode { AI, TEXT_ONLY }

    /** photoUrl, lastSeenArea and reportedAt describe the other side: the lost report, or a finder's upload. */
    public record MatchCard(Long lostPostId, String petName, String photoUrl, PetTraits.Species species,
                            String lastSeenArea, Instant reportedAt, int score, MatchLabel label,
                            List<String> reasons) {}

    /** message is null when there is nothing to explain. photoUrl is the caller's own stored photo. */
    public record MatchResponse(AnalysisMode analysisMode, String message, String photoUrl, List<MatchCard> matches) {}

    /** score and reasons are accepted for convenience only: the server works them out again before saving. */
    public record NotifyRequest(
            @Size(max = 300, message = "Note must be at most 300 characters") String finderNote,
            @NotBlank(message = "Upload a photo first")
                    @Size(max = 600, message = "Photo link is too long") String photoUrl,
            @Min(value = 0, message = "Score must be between 0 and 100")
                    @Max(value = 100, message = "Score must be between 0 and 100") Integer score,
            @Size(max = 20, message = "Too many reasons") List<String> reasons,
            @Size(max = 100, message = "Area must be at most 100 characters") String area) {}

    public record NotifyResponse(Long candidateId, PetMatchCandidate.Status status, boolean alreadySent) {}

    public record CandidateView(Long id, Long lostPostId, String petName, String petPhotoUrl, String finderPhotoUrl,
                                int score, MatchLabel label, List<String> reasons, String approxArea,
                                String finderNote, PetMatchCandidate.Status status, Instant createdAt) {}

    /** newCount counts every unanswered match of the caller, not only this page. */
    public record CandidatePage(List<CandidateView> items, int page, int size, long totalElements, int totalPages,
                                long newCount) {}

    /** conversationId is the chat with the finder, only after a confirm (null when it could not be opened). */
    public record CandidateAnswer(CandidateView candidate, Long conversationId) {}
}
