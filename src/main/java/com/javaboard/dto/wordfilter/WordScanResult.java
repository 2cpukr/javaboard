package com.javaboard.dto.wordfilter;

import java.util.List;

/**
 * What a search of saved texts for banned words found: how many of each kind were looked at, the hits (newest first
 * within each kind), and whether it stopped at the most hits shown.
 */
public record WordScanResult(List<Looked> looked, List<WordScanHit> hits, boolean full) {

    /** How many items of one kind were looked at, e.g. ("글", 20000). */
    public record Looked(String label, int count) {
    }
}
