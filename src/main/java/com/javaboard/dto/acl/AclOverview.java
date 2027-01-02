package com.javaboard.dto.acl;

import com.javaboard.domain.security.AclPermission;

import java.util.List;

/**
 * The permission overview (권한 관리): every member resource the administrator may see, parents before their children,
 * with who may do what, and, when a subject is chosen, whether that subject may and why.
 *
 * @param permissions the columns: every permission of the listed kinds, in order
 * @param subject     the chosen subject, or null for "who may" cells
 * @param levels      level choices for the subject form ({@code LEVEL:n})
 * @param groups      member group choices ({@code GROUP:code})
 */
public record AclOverview(List<AclPermission> permissions, List<Row> rows, Subject subject, List<Choice> levels,
                          List<Choice> groups) {

    /**
     * One resource.
     *
     * @param depth      0 for a top-level resource, 1 for its children...
     * @param open       whether it is in use (a closed board keeps its permissions)
     * @param own        whether it has rules of its own (otherwise its parent's apply)
     * @param same       whether every cell says what its parent's does, with or without rules of its own; false when
     *                   the parent is not on the page
     * @param parentKey  the resource it follows, or null
     * @param leftOut    who looks after the parent but not after this one, which has rules of its own
     * @param manageable whether the administrator may change its permissions (MANAGE on its kind's menu)
     */
    public record Row(String type, String key, String name, boolean open, int depth, boolean own, boolean same,
                      String parentKey, String parentName, List<Cell> cells, List<String> leftOut, boolean manageable) {
    }

    /**
     * One permission of a resource.
     *
     * @param applies whether the resource's kind has this permission at all
     * @param who     the subjects allowed (e.g. "Lv 3부터, VIP"), empty for none
     * @param differs whether the resource's parent says something else here
     * @param allowed with a subject chosen: whether it may, else null
     * @param reason  with a subject chosen: why it may not (who may, or the rule that refuses), else empty
     */
    public record Cell(boolean applies, String who, boolean differs, Boolean allowed, String reason) {

        public static final Cell NONE = new Cell(false, "", false, null, null);
    }

    /**
     * The chosen subject.
     *
     * @param choice the chosen option ({@code LEVEL:n}, {@code GROUP:code}), or empty
     * @param member the member's nickname when a member was asked for, or empty
     * @param label  what it is called on the page, or null when it was not found
     * @param detail what it counts as (a member's level and groups), or empty
     * @param everything whether it may do everything whatever the rules (a top administrator)
     * @param error  why it cannot be shown, or null
     */
    public record Subject(String choice, String member, String label, String detail, boolean everything, String error) {

        public boolean found() {
            return error == null;
        }
    }

    /** How many resources have rules of their own where they could follow a parent. */
    public long ownCount() {
        return rows.stream().filter(row -> row.own() && row.parentName() != null).count();
    }

    /** An option of the subject form. */
    public record Choice(String value, String label) {
    }
}
