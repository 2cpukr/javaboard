package com.javaboard.controller.app.point;

import com.javaboard.dto.app.AppPointPage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.point.PointQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The member's points in the app, as on the web (/my/points). */
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My activity", description = "회원 앱: 포인트")
public class AppPointController {

    private final PointQueryService points;

    public AppPointController(PointQueryService points) {
        this.points = points;
    }

    @GetMapping("/points")
    @Operation(summary = "내 포인트", description = "잔액, 곧 소멸할 포인트, 내역(새것부터)")
    public AppPointPage points(@RequestParam(defaultValue = "1") int page,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return AppPointPage.of(points.memberPage(principal.getUserId(), page));
    }
}
