package com.javaboard.service.slowquery;

/** One slow query record as the admin screen shows it. */
public record SlowQueryView(String time, String label, String detail, boolean cancelled, String took, String origin,
                            String member, String statement) {
}
