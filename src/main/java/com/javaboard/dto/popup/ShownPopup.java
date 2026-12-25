package com.javaboard.dto.popup;

/**
 * A popup as a site page draws it ({@code fragments/popup}). {@code key} is what the browser and the
 * app remember "다시 보지 않기" by: the popup's number, so a popup edited later stays hidden for those who chose it.
 * {@code imageFill}: its image fills it, or else keeps its own size. The body is {@code html} (web editor,
 * written by the site) or {@code text}. {@code clickUrl} is the counted link address ({@code null}: no link).
 * {@code hideLabel} is the "다시 보지 않기" box's text ({@code null}: none).
 */
public record ShownPopup(Long id, String key, String name, String type, int width, int height, Integer top,
                         Integer offsetX, String backgroundUrl, boolean imageFill, boolean rich, String html, String text, String clickUrl,
                         boolean newWindow, int hideDays, String hideLabel) {

    /** The box's text for {@code days}: "오늘 하루 보지 않기", "N일 동안 보지 않기", or null for 0. */
    public static String hideLabel(int days) {
        return days <= 0 ? null : days == 1 ? "오늘 하루 보지 않기" : days + "일 동안 보지 않기";
    }
}
