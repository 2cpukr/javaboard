package com.javaboard.dto.wordfilter;

import java.util.List;

/**
 * The words to search for ({@code words}: comma or line separated, e.g. "상품권, 카톡문의") and which kinds of saved text
 * to search, e.g. {@code ["article-title", "comment"]}.
 */
public record WordScanRequest(String words, List<String> kinds) {
}
