package com.javaboard.controller.member;

import java.util.Optional;

/**
 * A line of 내 정보 that leads to a page of its own (로그인 기록, 신고, 내 글 모음, ...), shown there and in the box "내 정보" of 마이페이지.
 * A new line is a new bean next to its page's controller, placed by {@code @Order} in the box {@link #profile} names;
 * {@link MyInfoPage} collects them.
 */
public interface MyInfoLine {

    /** The member's line, or empty while there is nothing to look at. */
    Optional<Line> of(Long userId);

    /** Whether it is about what the member shows of themselves, so that it stands in the box 프로필 and not in 계정. */
    default boolean profile() {
        return false;
    }

    /** Whether 내 정보 has a box of its own for it ({@link MyInfoSection}), so that the line stands on 마이페이지 only. */
    default boolean ownBox() {
        return false;
    }

    /**
     * @param id     the id of the link
     * @param now    how it stands, in a word or two
     * @param detail what is said after it in grey, {@code null} for none
     * @param alert  whether it is something the member should look at
     */
    record Line(String id, String name, String now, String detail, String path, boolean alert) {

        public Line(String id, String name, String now, String path) {
            this(id, name, now, null, path, false);
        }
    }
}
