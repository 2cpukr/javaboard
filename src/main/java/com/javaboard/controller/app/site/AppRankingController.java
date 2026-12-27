package com.javaboard.controller.app.site;

import com.javaboard.dto.ranking.RankingView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.ranking.RankingQueryService;
import com.javaboard.service.ranking.RankingSettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 회원순위 in the app, the same as the web's (/rankings): signed-in members only, 404 while the rankings are off. */
@RestController
@Tag(name = "App - Rankings", description = "회원 앱: 회원순위")
public class AppRankingController {

    private final RankingQueryService rankings;
    private final RankingSettings settings;

    public AppRankingController(RankingQueryService rankings, RankingSettings settings) {
        this.rankings = rankings;
        this.settings = settings;
    }

    @GetMapping(value = "/api/v1/rankings", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "회원순위", description = "period=week(지난주, 월요일부터) 또는 month(지난달). 사이트 시간대로 기간이 끝난 뒤 "
            + "한 번 센 결과: boards(points 얻은 포인트, articles 게시글, comments 댓글)마다 places[rank, name, key, icon, score], "
            + "동점은 같은 순위. 아직 센 기간이 없으면 from·to null, 빈 목록. 관리자가 순위를 껐으면(ranking.size 0) 404")
    public RankingView rankings(@RequestParam(required = false) String period) {
        if (!settings.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "회원순위를 사용하지 않습니다.");
        }
        return rankings.view(RankingQueryService.period(period));
    }
}
