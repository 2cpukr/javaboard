package com.javaboard.service.point.policy;

import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

/**
 * One part of the point policy page (/policies/points), made from the current settings of a module that gives or
 * takes points (everyday points, boards, attendance, …). A module adds its part with one more bean; empty leaves it
 * out (nothing set, or the feature off).
 */
public interface PointPolicySection {

    /** Smaller first. */
    int order();

    /** The part as {@code viewer} (null for a visitor) sees it now. */
    Optional<Section> section(Authentication viewer);

    /**
     * A titled list of short sentences, an optional table of rows (e.g. one per board) and an optional link to the
     * feature's page.
     */
    record Section(String id, String title, List<String> lines, List<Row> rows, String linkHref, String linkLabel) {

        public static Section of(String id, String title, List<String> lines) {
            return new Section(id, title, lines, List.of(), null, null);
        }
    }

    /** One row of a section's table: a name and its items ("글쓰기 +10점"). */
    record Row(String name, List<String> items) {
    }
}
