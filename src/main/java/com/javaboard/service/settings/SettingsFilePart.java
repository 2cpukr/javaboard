package com.javaboard.service.settings;

import com.javaboard.dto.settings.SettingsFileComparison.Boards;
import com.javaboard.dto.settings.SettingsFileComparison.Line;
import com.javaboard.dto.settings.SettingsFileComparison.Refused;

import java.util.List;
import java.util.Map;

/**
 * Something other than setting values that can be in the settings file (관리자 &gt; 설정 파일). A module adds a bean
 * ({@code @Order} is its place on the screen); {@link SettingsFileService} asks for its content, shows what an uploaded
 * one would change, and applies that. All run in the caller's transaction.
 *
 * @param <C> the content: a type written as JSON, with validation annotations an uploaded one must pass
 */
public interface SettingsFilePart<C> {

    /** Its name in the file. */
    String key();

    String title();

    /** A line under the title on the download screen, or {@code null}. */
    String note();

    /** Whether it is chosen for the download at first. */
    default boolean checked() {
        return true;
    }

    Class<C> contentType();

    C content();

    /** What applying the content would do to the site now; changes nothing by itself. */
    Proposal propose(C uploaded, Upload upload);

    /**
     * What an upload comes with beside the file.
     *
     * @param address the administrator's address, which must stay open
     * @param boards  which of the file's boards (its place in the file) each board here takes its settings from
     */
    record Upload(String address, Map<Long, Integer> boards) {
    }

    /**
     * What would change.
     *
     * @param title   the heading over the lines, with their number
     * @param note    a line under it, or {@code null}
     * @param folded  the name the lines are folded under, or {@code null} to show them
     * @param lines   the changes; empty when the site is so already
     * @param boards  the boards to choose for, or {@code null} for a part that has none; shown even without lines
     * @param refused what is left out, with the reason
     * @param apply   makes the changes
     */
    record Proposal(String title, String note, String folded, List<Line> lines, Boards boards, List<Refused> refused,
                    Runnable apply) {

        public Proposal(String title, String note, String folded, List<Line> lines, List<Refused> refused, Runnable apply) {
            this(title, note, folded, lines, null, refused, apply);
        }

        boolean shown() {
            return boards != null || !lines.isEmpty();
        }

        boolean changes() {
            return !lines.isEmpty() || boards != null && boards.here().stream().anyMatch(board -> !board.lines().isEmpty());
        }
    }
}
