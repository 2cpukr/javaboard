package com.javaboard.dto.wordfilter;

/**
 * One saved text with a searched word: its kind ("글", "댓글", "닉네임"), where it is, its name, the site path that opens
 * it, the word searched for as typed, the text around it ({@code before}, {@code found}, {@code after}) and its date.
 */
public record WordScanHit(String kind, String place, String title, String link, String word, String before, String found,
                          String after, String date) {
}
