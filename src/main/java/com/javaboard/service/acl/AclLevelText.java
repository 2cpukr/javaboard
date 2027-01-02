package com.javaboard.service.acl;

import com.javaboard.service.member.level.MemberLevels;

/** How the permission screens say who a level rule is about ("level n and above"), in words rather than numbers. */
final class AclLevelText {

    private AclLevelText() {
    }

    /** {@code 누구나}, {@code 회원만}, {@code Lv 5부터}; a level with a name of its own says both. */
    static String from(String level, String name) {
        return switch (number(level)) {
            case MemberLevels.VISITOR -> "누구나";
            case MemberLevels.NEW_MEMBER -> "회원만";
            default -> name(level, name) + "부터";
        };
    }

    /** {@code Lv 5}, or {@code Lv 5 단골} once the level has a name that says more. */
    static String name(String level, String name) {
        var plain = "Lv " + level;
        return name.isBlank() || name.equals(plain) || name.equals("레벨 " + level) ? plain : plain + " " + name;
    }

    /** The level a rule's subject key names; the highest there is for one that is no number. */
    static int number(String key) {
        try {
            return Integer.parseInt(key);
        } catch (NumberFormatException exception) {
            return Integer.MAX_VALUE;
        }
    }
}
