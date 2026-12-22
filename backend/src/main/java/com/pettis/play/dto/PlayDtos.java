// Shapes for games, challenges and the leaderboard.
// Feature: Games and Challenges.
package com.pettis.play.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Play & Challenges (Module 3, Moune). Bodies are checked field by field in the services. */
public final class PlayDtos {
    private PlayDtos() {}

    // ---------- trivia ----------

    public record TriviaQuestionView(Long id, String text, List<String> options, String category,
                                     String difficulty) {}

    public record TriviaStart(Long sessionId, Instant startedAt, int timeLimitSeconds,
                              List<TriviaQuestionView> questions) {}

    public record TriviaSubmit(List<Integer> answers, Integer durationSec) {}

    public record TriviaAnswerResult(Long questionId, String text, List<String> options, Integer yourAnswer,
                                     int correctIndex, boolean correct, String explanation) {}

    public record TriviaResult(Long sessionId, int correctCount, int questionCount, int speedBonus, int score,
                               int pointsAwarded, List<TriviaAnswerResult> answers, AwardView award) {}

    // ---------- memory ----------

    public record MemoryStartRequest(Integer pairs) {}

    public record MemoryStart(Long sessionId, int pairs, long seed, Instant startedAt, int timeLimitSeconds) {}

    public record MemorySubmit(Integer moves, Integer durationSec) {}

    public record MemoryResult(Long sessionId, int pairs, int moves, int durationSec, int timeBonus, int score,
                               int pointsAwarded, AwardView award) {}

    // ---------- points, badges ----------

    public record BadgeView(String id, String label, String emoji, String requirement, boolean earned,
                            Instant earnedAt) {}

    /** What one award changed. */
    public record AwardView(int points, int totalPoints, int level, boolean levelUp, int currentStreak,
                            List<BadgeView> newBadges) {}

    public record ResultView(Long id, String gameType, int score, int pointsAwarded, String details,
                             Instant startedAt, Instant completedAt) {}

    public record ResultPage(List<ResultView> items, int page, int size, long totalElements, int totalPages) {}

    public record ProfileView(String displayName, int totalPoints, int level, int pointsIntoLevel,
                              int pointsPerLevel, int currentStreak, int longestStreak, LocalDate lastActiveDate,
                              boolean showOnLeaderboard, long gamesPlayed, long challengesCompleted) {}

    public record MeView(ProfileView profile, List<BadgeView> badges, List<ResultView> recentResults) {}

    public record LeaderboardToggle(Boolean show) {}

    // ---------- challenges ----------

    public record ChallengeView(Long id, String title, String description, String kind, int targetCount,
                                int points, boolean requiresPhoto, int progress, boolean completed,
                                boolean checkedInToday, LocalDate periodStart, LocalDate periodEnd) {}

    public record CheckinResult(Long checkinId, ChallengeView challenge, boolean completedNow, int pointsAwarded,
                                String photoUrl, AwardView award) {}

    // ---------- leaderboard ----------

    public record LeaderboardRow(int rank, String displayName, int level, int points, boolean me) {}

    public record Leaderboard(String period, List<LeaderboardRow> top, LeaderboardRow myRow,
                              boolean showOnLeaderboard) {}
}
