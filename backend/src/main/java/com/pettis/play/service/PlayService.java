// Points, levels, streaks, badges and the leaderboard.
// Feature: Games and Challenges.
package com.pettis.play.service;

import com.pettis.auth.model.User;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.notifications.model.NotificationType;
import com.pettis.play.dto.PlayDtos.*;
import com.pettis.play.exception.PlayFieldException;
import com.pettis.play.model.BadgeType;
import com.pettis.play.model.GameSession;
import com.pettis.play.model.GameSessionStatus;
import com.pettis.play.model.GameType;
import com.pettis.play.model.PlayerBadge;
import com.pettis.play.model.PlayerProfile;
import com.pettis.play.repository.ChallengeCheckinRepository;
import com.pettis.play.repository.GameSessionRepository;
import com.pettis.play.repository.PlayerBadgeRepository;
import com.pettis.play.repository.PlayerProfileRepository;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Points, levels, streaks, badges and the leaderboard of Play & Challenges (Module 3, Moune). Every point goes through
 * {@link #award}. Days are counted in Asia/Dhaka; weeks run Monday to Sunday.
 */
@Service
public class PlayService {

    private static final Logger log = LoggerFactory.getLogger(PlayService.class);

    public static final ZoneId ZONE = ZoneId.of("Asia/Dhaka");
    static final int LEADERBOARD_SIZE = 20;
    static final int DEFAULT_SIZE = 10;
    static final int MAX_SIZE = 50;
    static final int TRIVIA_ACE_SCORE = 100;
    static final int MEMORY_MASTER_SCORE = 150;
    static final int CHAMP_PERIODS = 10;

    private final PlayerProfileRepository profiles;
    private final PlayerBadgeRepository badges;
    private final GameSessionRepository sessions;
    private final ChallengeCheckinRepository checkins;
    private final NotificationCenter notifications;
    private final TransactionTemplate newTx;

    public PlayService(PlayerProfileRepository profiles, PlayerBadgeRepository badges, GameSessionRepository sessions,
                       ChallengeCheckinRepository checkins, NotificationCenter notifications,
                       PlatformTransactionManager txManager) {
        this.profiles = profiles;
        this.badges = badges;
        this.sessions = sessions;
        this.checkins = checkins;
        this.notifications = notifications;
        this.newTx = new TransactionTemplate(txManager);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ---------- dates ----------

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static LocalDate weekStart(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    // ---------- profile ----------

    /** Creates the user's profile on first use, in its own short transaction; safe when two requests race. */
    public void ensureProfile(User user) {
        if (profiles.findByUserId(user.getId()).isPresent()) {
            return;
        }
        try {
            newTx.executeWithoutResult(status -> {
                PlayerProfile p = new PlayerProfile();
                p.setUser(user);
                p.setCreatedAt(Instant.now());
                profiles.saveAndFlush(p);
            });
        } catch (DataIntegrityViolationException e) {
            // created by a concurrent request: fine
        }
    }

    // ===== IMPORTANT: scoring, the only place that adds points =====
    /**
     * The one place points are given. Adds the points, updates level and streak (any scored activity today counts:
     * same day no change, the previous day +1, otherwise back to 1), then checks badges. New badges are saved
     * unique-constraint safe and a BADGE_EARNED notification is sent after the transaction commits.
     */
    @Transactional
    public AwardView award(User user, int points, String reason) {
        ensureProfile(user);
        PlayerProfile p = profiles.lockByUserId(user.getId()).orElseThrow();
        int oldLevel = p.getLevel();
        int add = Math.max(0, points);
        p.setTotalPoints(p.getTotalPoints() + add);
        p.setLevel(PlayerProfile.levelFor(p.getTotalPoints()));

        LocalDate today = today();
        LocalDate last = p.getLastActiveDate();
        if (last == null || !last.equals(today)) {
            int streak = last != null && last.plusDays(1).equals(today) ? p.getCurrentStreak() + 1 : 1;
            p.setCurrentStreak(streak);
            p.setLongestStreak(Math.max(p.getLongestStreak(), streak));
            p.setLastActiveDate(today);
        }
        profiles.saveAndFlush(p);

        List<BadgeType> earned = evaluateBadges(user.getId(), p);
        Instant now = Instant.now();
        List<BadgeView> newBadges = earned.stream().map(b -> badgeView(b, now)).toList();
        if (!earned.isEmpty()) {
            afterCommit(() -> {
                for (BadgeType b : earned) {
                    try {
                        notifications.notify(user, NotificationType.BADGE_EARNED, "New badge: " + b.emoji() + " "
                                + b.label(), b.requirement() + ". Well done!", "/play");
                    } catch (Exception e) {
                        log.warn("Could not send badge notification: {}", e.getMessage());
                    }
                }
            });
        }
        log.debug("Awarded {} points to user {} ({})", add, user.getId(), reason);
        return new AwardView(add, p.getTotalPoints(), p.getLevel(), p.getLevel() > oldLevel, p.getCurrentStreak(),
                newBadges);
    }

    private List<BadgeType> evaluateBadges(Long userId, PlayerProfile p) {
        Set<BadgeType> have = badges.findByUserIdOrderByEarnedAtAsc(userId).stream()
                .map(PlayerBadge::getBadge).collect(Collectors.toSet());
        List<BadgeType> earned = new ArrayList<>();
        Long completedPeriods = null;
        Instant now = Instant.now();
        for (BadgeType b : BadgeType.values()) {
            if (have.contains(b)) {
                continue;
            }
            boolean qualifies = switch (b) {
                case FIRST_GAME -> sessions.countByUserIdAndStatus(userId, GameSessionStatus.COMPLETED) >= 1;
                case TRIVIA_ACE -> sessions.existsByUserIdAndStatusAndGameTypeAndScoreGreaterThanEqual(
                        userId, GameSessionStatus.COMPLETED, GameType.TRIVIA, TRIVIA_ACE_SCORE);
                case MEMORY_MASTER -> sessions.existsByUserIdAndStatusAndGameTypeAndScoreGreaterThanEqual(
                        userId, GameSessionStatus.COMPLETED, GameType.MEMORY_MATCH, MEMORY_MASTER_SCORE);
                case STREAK_3 -> p.getLongestStreak() >= 3;
                case STREAK_7 -> p.getLongestStreak() >= 7;
                case CHALLENGE_STARTER, CHALLENGE_CHAMP -> {
                    if (completedPeriods == null) {
                        completedPeriods = checkins.countByUserIdAndPointsGreaterThan(userId, 0);
                    }
                    yield completedPeriods >= (b == BadgeType.CHALLENGE_STARTER ? 1 : CHAMP_PERIODS);
                }
                case LEVEL_5 -> p.getLevel() >= 5;
            };
            if (qualifies && badges.insertIfAbsent(userId, b.name(), now) == 1) {
                earned.add(b);
            }
        }
        return earned;
    }

    private static void afterCommit(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    // ---------- reading ----------

    @Transactional(readOnly = true)
    public MeView me(User user) {
        ensureProfile(user);
        PlayerProfile p = profiles.findByUserId(user.getId()).orElseThrow();
        Map<BadgeType, Instant> earned = new HashMap<>();
        for (PlayerBadge b : badges.findByUserIdOrderByEarnedAtAsc(user.getId())) {
            earned.put(b.getBadge(), b.getEarnedAt());
        }
        List<BadgeView> all = new ArrayList<>();
        for (BadgeType b : BadgeType.values()) {
            Instant at = earned.get(b);
            all.add(new BadgeView(b.name(), b.label(), b.emoji(), b.requirement(), at != null, at));
        }
        List<ResultView> recent = sessions.findByUserIdAndStatusOrderByCompletedAtDescIdDesc(user.getId(),
                GameSessionStatus.COMPLETED, PageRequest.of(0, 10)).getContent().stream()
                .map(PlayService::resultView).toList();
        return new MeView(profileView(user, p), all, recent);
    }

    @Transactional(readOnly = true)
    public ResultPage history(User user, String gameType, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int pg = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (pg < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        GameType type = null;
        if (gameType != null && !gameType.isBlank()) {
            try {
                type = GameType.valueOf(gameType.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                problems.put("gameType", "gameType must be TRIVIA or MEMORY_MATCH");
            }
        }
        if (!problems.isEmpty()) {
            throw new PlayFieldException(problems);
        }
        PageRequest pr = PageRequest.of(pg, n);
        Page<GameSession> found = type == null
                ? sessions.findByUserIdAndStatusOrderByCompletedAtDescIdDesc(user.getId(),
                        GameSessionStatus.COMPLETED, pr)
                : sessions.findByUserIdAndStatusAndGameTypeOrderByCompletedAtDescIdDesc(user.getId(),
                        GameSessionStatus.COMPLETED, type, pr);
        return new ResultPage(found.getContent().stream().map(PlayService::resultView).toList(), pg, n,
                found.getTotalElements(), found.getTotalPages());
    }

    @Transactional
    public ProfileView setLeaderboardVisibility(User user, LeaderboardToggle body) {
        if (body == null || body.show() == null) {
            throw new PlayFieldException("show", "show must be true or false");
        }
        ensureProfile(user);
        PlayerProfile p = profiles.lockByUserId(user.getId()).orElseThrow();
        p.setShowOnLeaderboard(body.show());
        profiles.saveAndFlush(p);
        return profileView(user, p);
    }

    /**
     * Top 20 by points (WEEK: points from games completed and challenges completed since Monday, ALL: total points).
     * Only short display names, never emails. Hidden players are left out of the list but still see their own rank.
     */
    @Transactional(readOnly = true)
    public Leaderboard leaderboard(User user, String period) {
        String per = period == null || period.isBlank() ? "WEEK" : period.trim().toUpperCase(Locale.ROOT);
        if (!per.equals("WEEK") && !per.equals("ALL")) {
            throw new PlayFieldException("period", "period must be WEEK or ALL");
        }
        ensureProfile(user);
        PlayerProfile mine = profiles.findByUserId(user.getId()).orElseThrow();
        Long myId = user.getId();

        List<LeaderboardRow> top = new ArrayList<>();
        LeaderboardRow myRow = null;
        if (per.equals("ALL")) {
            List<PlayerProfile> best = profiles.topAllTime(PageRequest.of(0, LEADERBOARD_SIZE));
            for (int i = 0; i < best.size(); i++) {
                PlayerProfile p = best.get(i);
                boolean me = p.getUser().getId().equals(myId);
                LeaderboardRow row = new LeaderboardRow(i + 1, displayName(p.getUser().getFullName()), p.getLevel(),
                        p.getTotalPoints(), me);
                top.add(row);
                if (me) {
                    myRow = row;
                }
            }
            if (myRow == null) {
                long above = profiles.countVisibleAbove(mine.getTotalPoints(), myId);
                myRow = new LeaderboardRow((int) above + 1, displayName(user.getFullName()), mine.getLevel(),
                        mine.getTotalPoints(), true);
            }
        } else {
            LocalDate monday = weekStart(today());
            Instant since = monday.atStartOfDay(ZONE).toInstant();
            Map<Long, Long> points = new HashMap<>();
            for (Object[] r : sessions.sumPointsSince(since)) {
                points.merge((Long) r[0], ((Number) r[1]).longValue(), Long::sum);
            }
            for (Object[] r : checkins.sumPointsSince(monday)) {
                points.merge((Long) r[0], ((Number) r[1]).longValue(), Long::sum);
            }
            points.values().removeIf(v -> v <= 0);
            List<PlayerProfile> ranked = points.isEmpty() ? List.of()
                    : profiles.findWithUserByUserIds(points.keySet()).stream()
                    .filter(PlayerProfile::isShowOnLeaderboard)
                    .sorted(Comparator.comparingLong((PlayerProfile p) -> points.get(p.getUser().getId())).reversed()
                            .thenComparing(Comparator.comparingInt(PlayerProfile::getLevel).reversed())
                            .thenComparing(p -> p.getUser().getId()))
                    .toList();
            for (int i = 0; i < ranked.size() && i < LEADERBOARD_SIZE; i++) {
                PlayerProfile p = ranked.get(i);
                boolean me = p.getUser().getId().equals(myId);
                LeaderboardRow row = new LeaderboardRow(i + 1, displayName(p.getUser().getFullName()), p.getLevel(),
                        (int) Math.min(Integer.MAX_VALUE, points.get(p.getUser().getId())), me);
                top.add(row);
                if (me) {
                    myRow = row;
                }
            }
            if (myRow == null) {
                long myPoints = points.getOrDefault(myId, 0L);
                long above = ranked.stream()
                        .filter(p -> !p.getUser().getId().equals(myId) && points.get(p.getUser().getId()) > myPoints)
                        .count();
                myRow = new LeaderboardRow((int) above + 1, displayName(user.getFullName()), mine.getLevel(),
                        (int) Math.min(Integer.MAX_VALUE, myPoints), true);
            }
        }
        return new Leaderboard(per, top, myRow, mine.isShowOnLeaderboard());
    }

    // ---------- helpers ----------

    private ProfileView profileView(User user, PlayerProfile p) {
        long games = sessions.countByUserIdAndStatus(user.getId(), GameSessionStatus.COMPLETED);
        long challenges = checkins.countByUserIdAndPointsGreaterThan(user.getId(), 0);
        return new ProfileView(displayName(user.getFullName()), p.getTotalPoints(), p.getLevel(),
                p.getTotalPoints() % PlayerProfile.POINTS_PER_LEVEL, PlayerProfile.POINTS_PER_LEVEL,
                p.getCurrentStreak(), p.getLongestStreak(), p.getLastActiveDate(), p.isShowOnLeaderboard(), games,
                challenges);
    }

    static BadgeView badgeView(BadgeType b, Instant earnedAt) {
        return new BadgeView(b.name(), b.label(), b.emoji(), b.requirement(), true, earnedAt);
    }

    static ResultView resultView(GameSession s) {
        return new ResultView(s.getId(), s.getGameType().name(), s.getScore() == null ? 0 : s.getScore(),
                s.getPointsAwarded(), s.getDetails(), s.getStartedAt(), s.getCompletedAt());
    }

    /** "Rafi Karim" becomes "Rafi K."; never the email. */
    public static String displayName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Player";
        }
        String[] parts = fullName.trim().split("\\s+");
        String first = parts[0].length() > 20 ? parts[0].substring(0, 20) : parts[0];
        if (parts.length == 1) {
            return first;
        }
        String last = parts[parts.length - 1];
        return first + " " + last.substring(0, 1).toUpperCase(Locale.ROOT) + ".";
    }
}
