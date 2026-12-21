// The list of stickers.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The built-in, original sticker packs (artwork lives in frontend/src/features/messaging/components/Sticker.js and is drawn as inline SVG).
 * The server only accepts these keys, so a message can never point at an unknown or external image.
 */
public final class StickerCatalog {
    private StickerCatalog() {}

    public static final Map<String, List<String>> PACKS = new LinkedHashMap<>();

    static {
        PACKS.put("happy-paws", List.of("wag", "zoomies", "treat", "good-pup", "belly-rub", "fetch", "nap", "howl",
                "love", "high-paw"));
        PACKS.put("cat-moods", List.of("purr", "grumpy", "loaf", "curious", "sleepy", "pounce", "judging", "yarn",
                "love", "hiss"));
        PACKS.put("pet-care-tips", List.of("water", "vaccine", "brush", "walk", "vet", "healthy-food", "nail-trim",
                "play-time", "rest", "checkup"));
        PACKS.put("little-friends", List.of("bunny-hop", "bird-song", "fish-bubbles", "hamster-wheel", "turtle-slow",
                "parrot-hello", "guinea-squeak", "bunny-carrot", "bird-love", "fish-friends"));
    }

    public static final Set<String> KEYS = PACKS.entrySet().stream()
            .flatMap(e -> e.getValue().stream().map(s -> e.getKey() + "/" + s))
            .collect(Collectors.toUnmodifiableSet());

    public static boolean isKnown(String key) {
        return key != null && KEYS.contains(key);
    }
}
