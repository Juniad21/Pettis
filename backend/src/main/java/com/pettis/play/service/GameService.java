// Runs trivia and memory games and scores them on the server.
// Feature: Games and Challenges.
package com.pettis.play.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.PlayRateLimiter;
import com.pettis.play.dto.PlayDtos.*;
import com.pettis.play.exception.PlayFieldException;
import com.pettis.play.model.GameSession;
import com.pettis.play.model.GameSessionStatus;
import com.pettis.play.model.GameType;
import com.pettis.play.model.TriviaDifficulty;
import com.pettis.play.model.TriviaQuestion;
import com.pettis.play.repository.GameSessionRepository;
import com.pettis.play.repository.TriviaQuestionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pet Trivia and Memory Match (Module 3, Moune). Scoring is server-authoritative: trivia is graded here against the
 * stored question ids and elapsed time is measured from the server's start time, so a client cannot simply post a
 * high score. A session can be submitted once.
 */
@Service
public class GameService {

    static final int TRIVIA_QUESTIONS = 10;
    static final Duration TRIVIA_LIMIT = Duration.ofMinutes(15);
    static final Duration MEMORY_LIMIT = Duration.ofMinutes(30);
    static final List<Integer> MEMORY_PAIRS = List.of(6, 8, 10);
    static final String NOT_FOUND = "Game not found";
    static final String NOT_ACCEPTED = "Result not accepted";

    /** A refusal that must still save the session as EXPIRED, so the transaction is not rolled back for it. */
    public static class GameRejectedException extends ApiException {
        public GameRejectedException(HttpStatus status, String message) {
            super(status, message);
        }
    }

    private final GameSessionRepository sessions;
    private final TriviaQuestionRepository questions;
    private final PlayService play;
    private final PlayRateLimiter limiter;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Random random = new SecureRandom();

    public GameService(GameSessionRepository sessions, TriviaQuestionRepository questions, PlayService play,
                       PlayRateLimiter limiter) {
        this.sessions = sessions;
        this.questions = questions;
        this.play = play;
        this.limiter = limiter;
    }

    // ---------- trivia ----------

    @Transactional
    public TriviaStart startTrivia(User user) {
        List<TriviaQuestion> active = questions.findByActiveTrue();
        if (active.isEmpty()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Trivia questions are not ready yet");
        }
        List<TriviaQuestion> picked = pick(active, TRIVIA_QUESTIONS, random);

        limiter.check(PlayRateLimiter.Action.TRIVIA_START, user.getId()); // checked last

        GameSession s = new GameSession();
        s.setUser(user);
        s.setGameType(GameType.TRIVIA);
        s.setStatus(GameSessionStatus.STARTED);
        s.setStartedAt(Instant.now());
        // each question's options are shown in a random order; orders.get(i).get(p) is the original index at p
        List<List<Integer>> orders = new ArrayList<>();
        for (int i = 0; i < picked.size(); i++) {
            List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3));
            Collections.shuffle(order, random);
            orders.add(order);
        }
        s.setPayload(json(Map.of("questionIds", picked.stream().map(TriviaQuestion::getId).toList(),
                "orders", orders)));
        s = sessions.saveAndFlush(s);
        List<TriviaQuestionView> views = new ArrayList<>();
        for (int i = 0; i < picked.size(); i++) {
            TriviaQuestion q = picked.get(i);
            views.add(new TriviaQuestionView(q.getId(), q.getText(), shown(q.options(), orders.get(i)),
                    q.getCategory().name(), q.getDifficulty().name()));
        }
        return new TriviaStart(s.getId(), s.getStartedAt(), (int) TRIVIA_LIMIT.getSeconds(), views);
    }

    @Transactional(noRollbackFor = GameRejectedException.class)
    public TriviaResult submitTrivia(User user, Long sessionId, TriviaSubmit body) {
        GameSession s = ownedStarted(user, sessionId, GameType.TRIVIA);
        List<Long> ids = idsOf(s);

        Map<String, String> problems = new LinkedHashMap<>();
        List<Integer> answers = body == null ? null : body.answers();
        if (answers == null) {
            problems.put("answers", "Please send your answers");
        } else if (answers.size() != ids.size()) {
            problems.put("answers", "Expected " + ids.size() + " answers");
        } else if (answers.stream().anyMatch(a -> a != null && (a < 0 || a > 3))) {
            problems.put("answers", "Each answer must be 0 to 3, or empty when skipped");
        }
        if (body != null && body.durationSec() != null && body.durationSec() < 0) {
            problems.put("durationSec", "durationSec must be 0 or more");
        }
        if (!problems.isEmpty()) {
            throw new PlayFieldException(problems);
        }

        Instant now = Instant.now();
        long elapsed = Duration.between(s.getStartedAt(), now).getSeconds();
        if (elapsed > TRIVIA_LIMIT.getSeconds()) {
            expire(s, "Expired");
            throw new GameRejectedException(HttpStatus.CONFLICT, "This game has expired. Please start a new one.");
        }

        Map<Long, TriviaQuestion> byId = questions.findAllById(ids).stream()
                .collect(Collectors.toMap(TriviaQuestion::getId, Function.identity()));
        List<List<Integer>> orders = ordersOf(s, ids.size());
        int correct = 0;
        List<TriviaAnswerResult> results = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            TriviaQuestion q = byId.get(ids.get(i));
            Integer given = answers.get(i);
            if (q == null) {
                results.add(new TriviaAnswerResult(ids.get(i), "This question is no longer available", List.of(),
                        given, -1, false, ""));
                continue;
            }
            List<Integer> order = orders.get(i);
            int correctShown = order.indexOf(q.getCorrectIndex());
            boolean ok = given != null && given == correctShown;
            if (ok) {
                correct++;
            }
            results.add(new TriviaAnswerResult(q.getId(), q.getText(), shown(q.options(), order), given,
                    correctShown, ok, q.getExplanation()));
        }
        int bonus = triviaSpeedBonus(elapsed, correct, ids.size());
        int score = correct * 10 + bonus;

        s.setStatus(GameSessionStatus.COMPLETED);
        s.setCompletedAt(now);
        s.setScore(score);
        s.setPointsAwarded(score);
        s.setDetails(correct + "/" + ids.size() + " correct");
        sessions.saveAndFlush(s);
        AwardView award = play.award(user, score, "Pet Trivia");
        return new TriviaResult(s.getId(), correct, ids.size(), bonus, score, score, results, award);
    }

    // ---------- memory ----------

    @Transactional
    public MemoryStart startMemory(User user, MemoryStartRequest body) {
        Integer pairs = body == null ? null : body.pairs();
        if (pairs == null || !MEMORY_PAIRS.contains(pairs)) {
            throw new PlayFieldException("pairs", "Choose 6, 8 or 10 pairs");
        }
        limiter.check(PlayRateLimiter.Action.MEMORY_START, user.getId()); // checked last

        long seed = random.nextInt(Integer.MAX_VALUE);
        GameSession s = new GameSession();
        s.setUser(user);
        s.setGameType(GameType.MEMORY_MATCH);
        s.setStatus(GameSessionStatus.STARTED);
        s.setStartedAt(Instant.now());
        s.setPayload(json(Map.of("pairs", pairs, "seed", seed)));
        s = sessions.saveAndFlush(s);
        return new MemoryStart(s.getId(), pairs, seed, s.getStartedAt(), (int) MEMORY_LIMIT.getSeconds());
    }

    @Transactional(noRollbackFor = GameRejectedException.class)
    public MemoryResult submitMemory(User user, Long sessionId, MemorySubmit body) {
        GameSession s = ownedStarted(user, sessionId, GameType.MEMORY_MATCH);
        int pairs = readTree(s).path("pairs").asInt(0);

        Map<String, String> problems = new LinkedHashMap<>();
        Integer moves = body == null ? null : body.moves();
        Integer duration = body == null ? null : body.durationSec();
        if (moves == null || moves < 0 || moves > 10_000) {
            problems.put("moves", "moves must be a number from 0 to 10000");
        }
        if (duration == null || duration < 0 || duration > 24 * 3600) {
            problems.put("durationSec", "durationSec must be a number of seconds");
        }
        if (!problems.isEmpty()) {
            throw new PlayFieldException(problems);
        }

        Instant now = Instant.now();
        long elapsed = Duration.between(s.getStartedAt(), now).getSeconds();
        double minimum = pairs * 1.5;
        boolean plausible = pairs > 0
                && moves >= pairs
                && duration >= minimum
                && elapsed >= minimum
                && duration <= elapsed + 10
                && elapsed <= MEMORY_LIMIT.getSeconds();
        if (!plausible) {
            expire(s, NOT_ACCEPTED);
            throw new GameRejectedException(HttpStatus.UNPROCESSABLE_ENTITY, NOT_ACCEPTED);
        }

        // the client's own timer, but never much shorter than what the server measured
        long effective = Math.max(duration, elapsed - 20);
        int bonus = memoryTimeBonus(pairs, effective);
        int score = Math.max(10, pairs * 20 - (moves - pairs) * 3) + bonus;

        s.setStatus(GameSessionStatus.COMPLETED);
        s.setCompletedAt(now);
        s.setScore(score);
        s.setPointsAwarded(score);
        s.setDetails(pairs + " pairs in " + moves + " moves");
        sessions.saveAndFlush(s);
        AwardView award = play.award(user, score, "Memory Match");
        return new MemoryResult(s.getId(), pairs, moves, duration, bonus, score, score, award);
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: ownership check, a game can be sent in once and only by its player =====
    private GameSession ownedStarted(User user, Long sessionId, GameType type) {
        GameSession s = sessions.lockOwned(sessionId, user.getId())
                .filter(g -> g.getGameType() == type)
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (s.getStatus() == GameSessionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "This game has already been submitted");
        }
        if (s.getStatus() == GameSessionStatus.EXPIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "This game has expired. Please start a new one.");
        }
        return s;
    }

    private void expire(GameSession s, String details) {
        s.setStatus(GameSessionStatus.EXPIRED);
        s.setDetails(details);
        sessions.saveAndFlush(s);
    }

    // ===== IMPORTANT: scoring, points are worked out on the server only =====
    /** Full 20 under 60 s, none over 180 s, linear between, scaled by the share of correct answers. */
    static int triviaSpeedBonus(long elapsedSec, int correct, int total) {
        if (total <= 0 || correct <= 0) {
            return 0;
        }
        double speed = elapsedSec <= 60 ? 1.0 : elapsedSec >= 180 ? 0.0 : (180.0 - elapsedSec) / 120.0;
        return (int) Math.round(20 * speed * correct / total);
    }

    // ===== IMPORTANT: scoring, points are worked out on the server only =====
    /** Full 20 within 5 s per pair, none from 15 s per pair, linear between. */
    static int memoryTimeBonus(int pairs, long seconds) {
        double fast = pairs * 5.0;
        double slow = pairs * 15.0;
        if (seconds <= fast) {
            return 20;
        }
        if (seconds >= slow) {
            return 0;
        }
        return (int) Math.round(20 * (slow - seconds) / (slow - fast));
    }

    /** About 4 easy, 4 medium and 2 hard, topped up from the rest, ordered easy to hard. */
    static List<TriviaQuestion> pick(List<TriviaQuestion> active, int count, Random random) {
        Map<TriviaDifficulty, List<TriviaQuestion>> byLevel = new EnumMap<>(TriviaDifficulty.class);
        for (TriviaQuestion q : active) {
            byLevel.computeIfAbsent(q.getDifficulty(), k -> new ArrayList<>()).add(q);
        }
        byLevel.values().forEach(l -> Collections.shuffle(l, random));
        Map<TriviaDifficulty, Integer> want = Map.of(TriviaDifficulty.EASY, 4, TriviaDifficulty.MEDIUM, 4,
                TriviaDifficulty.HARD, 2);
        List<TriviaQuestion> picked = new ArrayList<>();
        List<TriviaQuestion> rest = new ArrayList<>();
        for (TriviaDifficulty d : TriviaDifficulty.values()) {
            List<TriviaQuestion> l = byLevel.getOrDefault(d, List.of());
            int n = Math.min(want.getOrDefault(d, 0), l.size());
            picked.addAll(l.subList(0, n));
            rest.addAll(l.subList(n, l.size()));
        }
        Collections.shuffle(rest, random);
        for (TriviaQuestion q : rest) {
            if (picked.size() >= count) {
                break;
            }
            picked.add(q);
        }
        if (picked.size() > count) {
            picked = new ArrayList<>(picked.subList(0, count));
        }
        picked.sort(Comparator.comparing(TriviaQuestion::getDifficulty));
        return picked;
    }

    private List<Long> idsOf(GameSession s) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : readTree(s).path("questionIds")) {
            ids.add(n.asLong());
        }
        return ids;
    }

    /** The option order shown for each question; the original order when it is missing or malformed. */
    private List<List<Integer>> ordersOf(GameSession s, int count) {
        JsonNode node = readTree(s).path("orders");
        List<List<Integer>> orders = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            List<Integer> order = new ArrayList<>();
            for (JsonNode n : node.path(i)) {
                order.add(n.asInt(-1));
            }
            boolean valid = order.size() == 4 && order.containsAll(List.of(0, 1, 2, 3));
            orders.add(valid ? order : List.of(0, 1, 2, 3));
        }
        return orders;
    }

    static List<String> shown(List<String> options, List<Integer> order) {
        return order.stream().map(options::get).toList();
    }

    private JsonNode readTree(GameSession s) {
        try {
            return mapper.readTree(s.getPayload());
        } catch (Exception e) {
            throw new ApiException(HttpStatus.CONFLICT, "This game can no longer be submitted");
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Could not save the game", e);
        }
    }
}
