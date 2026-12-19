package com.javaboard.controller.ranking;

import com.javaboard.controller.site.SitePage;
import com.javaboard.service.ranking.RankingQueryService;
import com.javaboard.service.ranking.RankingSettings;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * 회원 순위 ({@code /rankings?period=week|month}, signed-in accounts only, SecurityConfig): the last finished week's or
 * month's point, post and comment rankings as counted once it ended. Off (404) while the shown size is 0.
 */
@SitePage
public class RankingController {

    public static final String PATH = "/rankings";

    private final RankingQueryService rankings;
    private final RankingSettings settings;

    public RankingController(RankingQueryService rankings, RankingSettings settings) {
        this.rankings = rankings;
        this.settings = settings;
    }

    @GetMapping(PATH)
    public String rankings(@RequestParam(required = false) String period, Model model) {
        if (!settings.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("ranking", rankings.view(RankingQueryService.period(period)));
        return "rankings";
    }
}
