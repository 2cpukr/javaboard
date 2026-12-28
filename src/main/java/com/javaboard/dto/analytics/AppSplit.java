package com.javaboard.dto.analytics;

/** One number of the app's two platforms. */
public record AppSplit(long android, long ios) {

    public long total() {
        return android + ios;
    }

    /** Android's part of both, in whole percent; the iPhone's is the rest of 100. */
    public long androidPercent() {
        return total() == 0 ? 0 : Math.round(android * 100.0 / total());
    }
}
