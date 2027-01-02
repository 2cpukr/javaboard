package com.javaboard.dto.collection;

import java.io.Serializable;

/**
 * Who can read a post of a collection, by its board's permissions; told to its member, and a visitor of one that members only may open. {@code level} is the lowest
 * member level that may (for {@link Kind#LEVEL}).
 */
public record CollectionScope(Kind kind, int level) implements Serializable {

    /** {@code rest}: what follows the label when a post was just added (only what every member may read is). */
    public enum Kind {
        EVERYONE("모두 공개", "라서 로그인하지 않은 사람도 봅니다."),
        MEMBERS("회원만", " 봅니다. 로그인하지 않은 사람에게는 제목만 보입니다."),
        LEVEL("레벨 %d 이상 회원만", ""),
        CHOSEN("허락된 회원만", ""),
        NOBODY("나만", "");

        private final String label;
        private final String rest;

        Kind(String label, String rest) {
            this.label = label;
            this.rest = rest;
        }
    }

    public static CollectionScope of(Kind kind) {
        return new CollectionScope(kind, 0);
    }

    /** Whether every member may read it: only such posts are put in a collection and shown there (user decision 2027-01-02). */
    public boolean everyMember() {
        return kind == Kind.EVERYONE || kind == Kind.MEMBERS;
    }

    public String label() {
        return kind.label.formatted(level);
    }

    public String rest() {
        return kind.rest;
    }

    /** The mark's class: everyone, members, or fewer. */
    public String tone() {
        return switch (kind) {
            case EVERYONE -> "pc-scope-all";
            case MEMBERS -> "pc-scope-members";
            default -> "pc-scope-few";
        };
    }
}
