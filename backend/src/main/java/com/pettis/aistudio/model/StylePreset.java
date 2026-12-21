// The picture styles people can choose.
// Feature: AI Pet Images.
package com.pettis.aistudio.model;

/**
 * AI Pet Studio style presets (Module 3, Moune). The label and description are shown to the user; the phrase is the
 * server's own wording that goes into the image prompt, so the user's text can never replace it.
 */
public enum StylePreset {
    CARTOON("Cartoon", "\uD83C\uDFA8", "Bright, bold cartoon look with clean outlines.",
            "colourful cartoon-style illustration with clean outlines and soft shading"),
    WATERCOLOR("Watercolour", "\uD83D\uDD8C\uFE0F", "Soft painted look with gentle colour washes.",
            "soft watercolour painting with gentle colour washes on textured paper"),
    SUPERHERO("Superhero", "\uD83E\uDDB8", "Your pet as a caped hero, ready to save the day.",
            "heroic comic-book style picture of the pet wearing a cape and a small mask, standing proudly"),
    ROYAL_PORTRAIT("Royal portrait", "\uD83D\uDC51", "A classic oil-painting portrait fit for royalty.",
            "classic oil-painting style royal portrait with a velvet cloak and a small crown"),
    STICKER("Sticker", "\uD83C\uDFF7\uFE0F", "A cute die-cut sticker with a white border.",
            "cute die-cut sticker design with a thick white border on a plain background"),
    PIXEL_ART("Pixel art", "\uD83D\uDC7E", "Retro video-game pixel style.",
            "retro 16-bit pixel-art picture with a limited colour palette"),
    HOLIDAY_CARD("Holiday card", "\uD83C\uDF89", "A cheerful festive greeting-card scene.",
            "cheerful festive greeting-card scene with warm lights and decorations"),
    CUSTOM("Custom", "\u2728", "Describe your own idea in the prompt box.",
            "creative picture in the style described in the creative detail below");

    private final String label;
    private final String emoji;
    private final String description;
    private final String promptPhrase;

    StylePreset(String label, String emoji, String description, String promptPhrase) {
        this.label = label;
        this.emoji = emoji;
        this.description = description;
        this.promptPhrase = promptPhrase;
    }

    public String label() {
        return label;
    }

    public String emoji() {
        return emoji;
    }

    public String description() {
        return description;
    }

    public String promptPhrase() {
        return promptPhrase;
    }
}
