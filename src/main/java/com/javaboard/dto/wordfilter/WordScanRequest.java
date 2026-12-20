package com.javaboard.dto.wordfilter;

import java.util.List;

/** Which kinds of saved text to search for banned words, e.g. {@code ["article", "comment"]}. */
public record WordScanRequest(List<String> kinds) {
}
