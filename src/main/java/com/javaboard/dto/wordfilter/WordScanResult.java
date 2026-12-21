package com.javaboard.dto.wordfilter;

import java.util.List;

/**
 * The search of saved texts for the administrator's words as it stands: whether it is still running, the words searched, how many of each kind were
 * looked at so far, the hits found so far (newest first within each kind), whether it stopped at the most hits shown,
 * when it started (in the service time zone; empty before any search), and why it failed, if it did.
 */
public record WordScanResult(boolean running, String words, List<Looked> looked, List<WordScanHit> hits, boolean full,
                             String startedAt, String failure) {

    /** How many items of one kind were looked at, e.g. ("글", 20000). */
    public record Looked(String label, int count) {
    }
}
