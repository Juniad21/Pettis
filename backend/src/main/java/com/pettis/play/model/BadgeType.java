// Every badge a player can earn.
// Feature: Games and Challenges.
package com.pettis.play.model;

/** Badges for Play & Challenges (Module 3, Moune). The requirement text is shown for locked badges. */
public enum BadgeType {
    FIRST_GAME("First game", "\uD83C\uDFAE", "Finish your first game"),
    TRIVIA_ACE("Trivia ace", "\uD83E\uDDE0", "Score 100 or more in Pet Trivia"),
    MEMORY_MASTER("Memory master", "\uD83C\uDCCF", "Score 150 or more in Memory Match"),
    STREAK_3("3-day streak", "\uD83D\uDD25", "Play or check in 3 days in a row"),
    STREAK_7("7-day streak", "\uD83C\uDF1F", "Play or check in 7 days in a row"),
    CHALLENGE_STARTER("Challenge starter", "\u2705", "Complete your first challenge"),
    CHALLENGE_CHAMP("Challenge champ", "\uD83C\uDFC6", "Complete 10 challenges"),
    LEVEL_5("Level 5", "\u2B50", "Reach level 5");

    private final String label;
    private final String emoji;
    private final String requirement;

    BadgeType(String label, String emoji, String requirement) {
        this.label = label;
        this.emoji = emoji;
        this.requirement = requirement;
    }

    public String label() {
        return label;
    }

    public String emoji() {
        return emoji;
    }

    public String requirement() {
        return requirement;
    }
}
