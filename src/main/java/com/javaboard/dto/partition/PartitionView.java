package com.javaboard.dto.partition;

/**
 * One partition: its name, what it holds ({@code 2026-11}, {@code 게시판 12}, {@code 기본}), the planner's row
 * estimate (negative: not counted yet), its size, its state (지난 달, 보관 중, 이번 달, 예정, 게시판) and, for a past month whose period is over,
 * the month to drop ({@code 202611}) or why it must stay.
 */
public record PartitionView(String name, String label, long rowEstimate, String size, String state, String month,
                            String refusal) {

    public boolean deletable() {
        return month != null && refusal == null;
    }
}
