// Works out when a product runs out.
// Feature: Smart Refill.
package com.pettis.refill.service;

import com.pettis.refill.model.RefillMode;
import com.pettis.refill.model.RefillStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure Smart Refill arithmetic (Module 3, Anik), with no Spring or database, so it is easy to test.
 * <ul>
 *   <li>FIXED: the interval is what the owner typed (clamped to 7..365).</li>
 *   <li>SMART: once at least 2 gaps between delivered refills exist, the rounded average of the last 3 gaps;
 *       otherwise floor(packUnits * quantity / dailyUsage); otherwise the typed interval.</li>
 *   <li>nextDueDate = base date + interval.</li>
 * </ul>
 * The frontend repeats the usage formula for its live preview (lib/shopFormat.js).
 */
public final class RefillMath {

    public static final int MIN_INTERVAL = 7;
    public static final int MAX_INTERVAL = 365;
    public static final int DEFAULT_INTERVAL = 30;
    /** Gaps kept for learning, and the minimum needed before learning replaces the estimate. */
    public static final int MAX_GAPS = 3;
    public static final int MIN_GAPS_TO_LEARN = 2;
    public static final ZoneId ZONE = ZoneId.of("Asia/Dhaka");

    public static final String OVERDUE = "OVERDUE";
    public static final String DUE_SOON = "DUE_SOON";
    public static final String ON_TRACK = "ON_TRACK";
    public static final String PAUSED = "PAUSED";

    private RefillMath() {
    }

    public static int clamp(long days) {
        return (int) Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, days));
    }

    /** floor(packUnits * quantity / dailyUsage) clamped to 7..365, or null without a positive daily usage. */
    public static Integer intervalFromUsage(int packUnits, int quantity, BigDecimal dailyUsage) {
        if (dailyUsage == null || dailyUsage.signum() <= 0) {
            return null;
        }
        BigDecimal units = BigDecimal.valueOf((long) Math.max(packUnits, 1) * Math.max(quantity, 1));
        return clamp(units.divide(dailyUsage, 0, RoundingMode.FLOOR).longValue());
    }

    /** Days between consecutive delivery dates (sorted oldest first), keeping only the last MAX_GAPS. */
    public static List<Integer> gapsInDays(List<LocalDate> deliveryDates) {
        List<LocalDate> sorted = new ArrayList<>(deliveryDates);
        sorted.sort(null);
        List<Integer> gaps = new ArrayList<>();
        for (int i = 1; i < sorted.size(); i++) {
            gaps.add((int) ChronoUnit.DAYS.between(sorted.get(i - 1), sorted.get(i)));
        }
        return gaps.size() <= MAX_GAPS ? gaps : new ArrayList<>(gaps.subList(gaps.size() - MAX_GAPS, gaps.size()));
    }

    /** Rounded average of the last 3 gaps clamped to 7..365, or null with fewer than 2 gaps. */
    public static Integer learnedInterval(List<Integer> gaps) {
        if (gaps == null || gaps.size() < MIN_GAPS_TO_LEARN) {
            return null;
        }
        List<Integer> last = gaps.size() <= MAX_GAPS ? gaps : gaps.subList(gaps.size() - MAX_GAPS, gaps.size());
        double avg = last.stream().mapToInt(Integer::intValue).average().orElse(DEFAULT_INTERVAL);
        return clamp(Math.round(avg));
    }

    // ===== IMPORTANT: scoring, decides how many days a product lasts =====
    public static int resolveInterval(RefillMode mode, Integer typedDays, int packUnits, int quantity,
                                      BigDecimal dailyUsage, List<Integer> gaps) {
        int typed = typedDays == null ? DEFAULT_INTERVAL : typedDays;
        if (mode != RefillMode.SMART) {
            return clamp(typed);
        }
        Integer learned = learnedInterval(gaps);
        if (learned != null) {
            return learned;
        }
        Integer fromUsage = intervalFromUsage(packUnits, quantity, dailyUsage);
        return fromUsage != null ? fromUsage : clamp(typed);
    }

    public static LocalDate nextDueDate(LocalDate base, int intervalDays) {
        return base.plusDays(intervalDays);
    }

    /** OVERDUE (due date passed), DUE_SOON (due within remindDaysBefore, today included), ON_TRACK, or PAUSED. */
    public static String dueState(RefillStatus status, LocalDate nextDue, int remindDaysBefore, LocalDate today) {
        if (status == RefillStatus.PAUSED) {
            return PAUSED;
        }
        if (nextDue.isBefore(today)) {
            return OVERDUE;
        }
        if (!nextDue.minusDays(remindDaysBefore).isAfter(today)) {
            return DUE_SOON;
        }
        return ON_TRACK;
    }

    /** True when a reminder is due today for this cycle. */
    public static boolean reminderDue(LocalDate nextDue, int remindDaysBefore, LocalDate lastReminderFor,
                                      LocalDate today) {
        return !nextDue.minusDays(remindDaysBefore).isAfter(today) && !nextDue.equals(lastReminderFor);
    }

    public static LocalDate dateOf(Instant instant) {
        return instant.atZone(ZONE).toLocalDate();
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }
}
