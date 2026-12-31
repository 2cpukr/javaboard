package com.javaboard.service.ranking;

import com.javaboard.service.board.home.QuickIconSource;
import com.javaboard.service.board.home.QuickIcons.QuickIcon;
import org.springframework.stereotype.Component;

import java.util.List;

/** 회원순위 among the icon shortcuts, the last: visitors see it as well, and pressing it asks them to sign in. */
@Component
class RankingQuickIcon implements QuickIconSource {

    private final RankingSettings settings;

    RankingQuickIcon(RankingSettings settings) {
        this.settings = settings;
    }

    @Override
    public List<QuickIcon> quickIcons() {
        return settings.enabled() ? List.of(new QuickIcon("ranking", "회원순위", "/rankings",
                "fragments/quick-icons :: trophy", Integer.MAX_VALUE, false, true, true)) : List.of();
    }
}
