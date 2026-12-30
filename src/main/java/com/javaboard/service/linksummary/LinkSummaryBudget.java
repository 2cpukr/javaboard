package com.javaboard.service.linksummary;

import com.javaboard.repository.link.LinkDetailRepository;
import com.javaboard.repository.link.LinkSummaryRepository;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** How often the AI may still be asked about links today: summaries and details together. */
@Component
class LinkSummaryBudget {

    private final LinkSummarySettings settings;
    private final LinkSummaryRepository summaries;
    private final LinkDetailRepository details;
    private final DisplayTime displayTime;

    LinkSummaryBudget(LinkSummarySettings settings, LinkSummaryRepository summaries, LinkDetailRepository details,
                      DisplayTime displayTime) {
        this.settings = settings;
        this.summaries = summaries;
        this.details = details;
        this.displayTime = displayTime;
    }

    boolean usedUp() {
        var today = displayTime.startOf(LocalDate.parse(displayTime.today()));
        return summaries.countByAskedAtGreaterThanEqual(today) + details.countByTriedAtGreaterThanEqual(today)
                >= settings.dailyLimit();
    }
}
