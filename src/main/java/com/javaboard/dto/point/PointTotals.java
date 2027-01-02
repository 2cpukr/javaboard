package com.javaboard.dto.point;

/** One member's points given (positive entries) and taken (negative entries, as a negative number) under a filter, and how many entries. */
public record PointTotals(long given, long taken, long entries) {
}
