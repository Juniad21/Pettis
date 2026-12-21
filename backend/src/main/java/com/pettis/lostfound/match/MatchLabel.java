// How strong a possible match is.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

public enum MatchLabel {
    HIGH, MEDIUM, LOW;

    public static MatchLabel of(int score) {
        return score >= 70 ? HIGH : score >= 45 ? MEDIUM : LOW;
    }
}
