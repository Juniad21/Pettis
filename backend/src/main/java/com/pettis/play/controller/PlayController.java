// Games, challenges, badges and the leaderboard.
// Feature: Games and Challenges.
package com.pettis.play.controller;

import com.pettis.auth.model.User;
import com.pettis.play.dto.PlayDtos.*;
import com.pettis.play.service.ChallengeService;
import com.pettis.play.service.GameService;
import com.pettis.play.service.PlayService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Play & Challenges (Module 3, Moune): games, challenges, points, badges and the leaderboard. */
@RestController
@RequestMapping("/api/play")
public class PlayController {

    private final PlayService play;
    private final GameService games;
    private final ChallengeService challenges;

    public PlayController(PlayService play, GameService games, ChallengeService challenges) {
        this.play = play;
        this.games = games;
        this.challenges = challenges;
    }

    // ---------- games ----------

    @PostMapping("/trivia/start")
    @ResponseStatus(HttpStatus.CREATED)
    public TriviaStart startTrivia(@AuthenticationPrincipal User user) {
        return games.startTrivia(user);
    }

    @PostMapping("/trivia/{sessionId}/submit")
    public TriviaResult submitTrivia(@AuthenticationPrincipal User user, @PathVariable Long sessionId,
                                     @RequestBody(required = false) TriviaSubmit body) {
        return games.submitTrivia(user, sessionId, body);
    }

    @PostMapping("/memory/start")
    @ResponseStatus(HttpStatus.CREATED)
    public MemoryStart startMemory(@AuthenticationPrincipal User user,
                                   @RequestBody(required = false) MemoryStartRequest body) {
        return games.startMemory(user, body);
    }

    @PostMapping("/memory/{sessionId}/submit")
    public MemoryResult submitMemory(@AuthenticationPrincipal User user, @PathVariable Long sessionId,
                                     @RequestBody(required = false) MemorySubmit body) {
        return games.submitMemory(user, sessionId, body);
    }

    // ---------- challenges ----------

    @GetMapping("/challenges")
    public List<ChallengeView> challenges(@AuthenticationPrincipal User user) {
        return challenges.list(user);
    }

    /** Multipart (or form): petId, note and photo are all optional, except photo when the challenge needs one. */
    @PostMapping("/challenges/{id}/checkin")
    public CheckinResult checkin(@AuthenticationPrincipal User user, @PathVariable Long id,
                                 @RequestParam(value = "petId", required = false) Long petId,
                                 @RequestParam(value = "note", required = false) String note,
                                 @RequestParam(value = "photo", required = false) MultipartFile photo) {
        return challenges.checkin(user, id, petId, note, photo);
    }

    // ---------- progress ----------

    @GetMapping("/me")
    public MeView me(@AuthenticationPrincipal User user) {
        return play.me(user);
    }

    @PatchMapping("/me/leaderboard")
    public ProfileView leaderboardVisibility(@AuthenticationPrincipal User user,
                                             @RequestBody(required = false) LeaderboardToggle body) {
        return play.setLeaderboardVisibility(user, body);
    }

    @GetMapping("/history")
    public ResultPage history(@AuthenticationPrincipal User user,
                              @RequestParam(required = false) String gameType,
                              @RequestParam(required = false) Integer page,
                              @RequestParam(required = false) Integer size) {
        return play.history(user, gameType, page, size);
    }

    @GetMapping("/leaderboard")
    public Leaderboard leaderboard(@AuthenticationPrincipal User user,
                                   @RequestParam(required = false) String period) {
        return play.leaderboard(user, period);
    }
}
