package com.javaboard.service.member.level;

import java.util.List;
import java.util.Map;

/**
 * Something that uses member levels (members at a level, board rules for a level, a mailing to a level and above...).
 * Each module that keeps levels provides one bean: lowering the highest level lists every use above it, and the
 * administrator picks the level each one moves to.
 */
public interface MemberLevelUsage {

    /**
     * What uses a level above {@code highest}; empty when nothing does.
     *
     * @throws com.javaboard.exception.BusinessException 409 when one of them cannot be moved now
     */
    List<Use> above(int highest);

    /**
     * Moves its own uses (among what {@link #above} just gave) to the picked levels, by {@link Use#key()}; in the
     * caller's transaction. Returns what undoing needs to know, kept until then.
     */
    List<Moved> move(List<Use> uses, Map<String, Integer> levels);

    /** Its own among {@code moved} that are still as the move left them; one changed since is left alone. */
    List<Moved> undoable(List<Moved> moved);

    /** Takes back its own moves (what {@link #undoable} just gave); in the caller's transaction. */
    void undo(List<Moved> moved);

    /**
     * One use of a level that goes away.
     *
     * @param key     names it among every bean's uses, e.g. {@code member:9}
     * @param menu    the admin menu whose MANAGE permission allows changing it
     * @param label   what administrators call it, e.g. "자료실 · 읽기, 다운로드"
     * @param detail  a second, smaller line, or null
     * @param level   the level it uses now
     * @param members how many members sit at the level, or 0 when this is not about members but a "level n and above"
     */
    record Use(String key, String menu, String label, String detail, int level, long members) {

        /** What moving it to {@code to} changed; {@code state} is whatever its own bean needs to undo it, or null. */
        public Moved movedTo(int to, String state) {
            return new Moved(key, menu, undoLabel(), level, to, state);
        }

        /** What undoing brings back, e.g. "자료실 게시판 · 읽기: 레벨 9 이상". */
        public String undoLabel() {
            return label + ": 레벨 " + level + " 이상";
        }
    }

    /**
     * One thing a lowered highest level changed.
     *
     * @param key   names it among every bean's moves
     * @param label what undoing brings back
     */
    record Moved(String key, String menu, String label, int from, int to, String state) {
    }
}
