package com.javaboard.controller.minigame;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Which part of the daily vote's page something was pressed on, to come back to: the page of the candidates or of the missed ones, {@code past} with the long list of past votes. */
public record DailyVoteBack(Integer page, Boolean missed, String past) {

    int number() {
        return page == null ? 1 : page;
    }

    boolean onMissed() {
        return Boolean.TRUE.equals(missed);
    }

    boolean morePast() {
        return past != null;
    }

    void addTo(RedirectAttributes redirect) {
        if (onMissed()) {
            redirect.addAttribute("missed", true);
        }
        if (morePast()) {
            redirect.addAttribute("past", "all");
        }
        if (number() > 1) {
            redirect.addAttribute("page", number());
        }
    }
}
