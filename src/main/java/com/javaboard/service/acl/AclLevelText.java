package com.javaboard.service.acl;

import com.javaboard.service.member.level.MemberLevels;

/** How the permission screens say who a level rule is about ("level n and above"), in words rather than numbers. */
final class AclLevelText {

    private AclLevelText() {
    }

    /** {@code 누구나}, {@code 회원만 (레벨 2부터)}, {@code 레벨 5부터}; a level with a name of its own says both. */
    static String of(String level, String name) {
        return isMembers(level) ? brief(level, name) + " (" + from(level, name) + ")" : brief(level, name);
    }

    /** {@link #of} for a narrow column: {@code 회원만} without its level. */
    static String brief(String level, String name) {
        if (String.valueOf(MemberLevels.VISITOR).equals(level)) {
            return "누구나";
        }
        return isMembers(level) ? "회원만" : from(level, name);
    }

    private static boolean isMembers(String level) {
        return String.valueOf(MemberLevels.NEW_MEMBER).equals(level);
    }

    private static String from(String level, String name) {
        var plain = "레벨 " + level;
        return (name.isBlank() || name.equals(plain) ? plain : plain + " " + name) + "부터";
    }
}
