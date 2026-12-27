package com.javaboard.dto.editor;

import java.util.List;

/**
 * What the post form needs for the web editor.
 *
 * @param enabled       the board takes post text through the editor
 * @param doc           the document to start from (JSON, already checked), or {@code null}
 * @param features      the feature keys allowed now (the toolbar shows only these)
 * @param phoneTools    the keys of those a phone shows first, in their order (the others wait behind "더보기")
 * @param colors        the text colors offered, as {@code key:label}
 * @param uploadUrl     where images are uploaded
 * @param imageUrl      where an uploaded one is shown: this address and its number
 * @param imageMaxBytes the largest image accepted
 * @param imageMaxSize  that size for people ("5MB")
 * @param losesFormat   the post was written with the editor but the board now takes plain text
 */
public record EditorFormView(boolean enabled, String doc, List<String> features, List<String> phoneTools,
                             List<String> colors, String uploadUrl, String imageUrl, long imageMaxBytes, String imageMaxSize, boolean losesFormat) {
}
