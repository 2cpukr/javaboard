package com.javaboard.controller.member;

import java.util.Optional;

/**
 * A line of 내 정보 that leads to a page of its own (포인트, 로그인 기록, 신고, ...), shown there and in the box "내 정보" of 마이페이지.
 * A new line is a new bean next to its page's controller, placed by {@code @Order}; {@link MyInfoPage} collects them.
 */
public interface MyInfoLine {

    /** The member's line, or empty while there is nothing to look at. */
    Optional<Line> of(Long userId);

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
