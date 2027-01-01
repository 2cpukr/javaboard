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
     * @param own        whether it has rules of its own (otherwise its parent's apply)
     * @param parentKey  the resource it follows, or null
     * @param manageable whether the administrator may change its permissions (MANAGE on its kind's menu)
     */
    public record Row(String type, String key, String typeLabel, String name, int depth, boolean own,
                      String parentKey, String parentName, List<Cell> cells, boolean manageable) {
    }

    /**
     * One permission of a resource.
     *
     * @param applies whether the resource's kind has this permission at all
     * @param who     the subjects allowed (e.g. "2 일반 이상, VIP"), empty for none
     * @param allowed with a subject chosen: whether it may, else null
     * @param reason  with a subject chosen: the rule that decides, or "규칙 없음"
     */
    public record Cell(boolean applies, String who, Boolean allowed, String reason) {

        public static final Cell NONE = new Cell(false, "", null, null);
    }

    /**
     * The chosen subject.
     *
     * @param choice the chosen option ({@code LEVEL:n}, {@code GROUP:code}), or empty
     * @param member the member's username when a member was asked for, or empty
     * @param label  what it is called on the page, or null when it was not found
     * @param error  why it cannot be shown, or null
     */
    public record Subject(String choice, String member, String label, String error) {

        public boolean found() {
            return error == null;
        }
    }

    /** An option of the subject form. */
    public record Choice(String value, String label) {
    }
}
