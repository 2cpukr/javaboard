package com.javaboard.controller.app;

import com.javaboard.dto.app.AppActivityPage;
import com.javaboard.dto.app.AppPointPage;
import com.javaboard.dto.app.AppReportPage;
import com.javaboard.dto.app.AppSignInPage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.app.OtherSignIns;
import com.javaboard.service.app.SignInDevices;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.MyBoardActivityService;
import com.javaboard.service.member.signin.SignInHistory;
import com.javaboard.service.point.PointQueryService;
import com.javaboard.service.report.MyReports;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The member's own activity in the app, as the web's member pages: points (/my/points), posts, comments and scraps
 * (/my/articles, /my/comments, /my/scraps) on the boards the member may read now, the sign-in history (/my/sign-ins)
 * and the devices signed in, to sign one or all the others out.
 */
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My activity", description = "회원 앱: 포인트, 내 글·댓글, 스크랩, 로그인 기록, 신고 내역")
public class AppActivityController {

    private final PointQueryService points;
    private final MyBoardActivityService activity;
    private final ArticleScrapService scraps;
    private final SignInHistory signIns;
    private final MyReports reports;
    private final OtherSignIns others;
    private final SignInDevices devices;

    public AppActivityController(PointQueryService points, MyBoardActivityService activity, ArticleScrapService scraps,
                                 SignInHistory signIns, MyReports reports, OtherSignIns others,
                                 SignInDevices devices) {
        this.devices = devices;
        this.others = others;
        this.reports = reports;
        this.points = points;
        this.activity = activity;
        this.scraps = scraps;
        this.signIns = signIns;
    }

    @GetMapping("/sign-ins")
    @Operation(summary = "내 로그인 기록", description = "최근 90일의 로그인 성공과 내 계정으로 실패한 시도, 새것부터 한 쪽 "
            + SignInHistory.PAGE_SIZE + "개(웹 /my/sign-ins와 같음)")
    public AppSignInPage signIns(@RequestParam(defaultValue = "1") int page,
                                 @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return AppSignInPage.of(signIns.page(principal.getUserId(), page));
    }

    @GetMapping("/devices")
    @Operation(summary = "로그인한 기기", description = "지금 로그인되어 있는 브라우저·앱·AI 앱. 이 앱이 맨 위(current), 나머지는 마지막에 쓴 순서")
    public List<SignInDevices.Device> devices(@AuthenticationPrincipal DatabaseUserPrincipal principal,
                                              HttpServletRequest request) {
        return devices.list(principal.getUserId(), SignInDevices.app(AppTokenAuthentication.requireSessionId(request)));
    }

    @DeleteMapping("/devices/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "기기 하나 로그아웃", description = "key는 목록의 값. 이미 로그아웃되었거나 이 앱이면 404")
    public void endDevice(@PathVariable String key, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                          HttpServletRequest request) {
        if (!devices.end(principal.getUserId(), key,
                SignInDevices.app(AppTokenAuthentication.requireSessionId(request)))) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "이미 로그아웃된 기기입니다.");
        }
    }

    @PostMapping("/sign-ins/end-others")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "다른 기기 모두 로그아웃", description = "이 앱의 로그인만 남기고 다른 컴퓨터·휴대폰·앱의 로그인과 연결한 AI 앱을 모두 끊음")
    public void endOtherSignIns(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request) {
        others.endFromApp(principal.getUserId(), AppTokenAuthentication.requireSessionId(request));
    }

    @GetMapping("/reports")
    @Operation(summary = "내 신고 내역", description = "내가 신고한 글·댓글·쪽지와 처리 상태, 새것부터 한 쪽 " + MyReports.PAGE_SIZE
            + "개(웹 /my/reports와 같음). 신고를 쓰는 곳이 없으면 404")
    public AppReportPage reports(@RequestParam(defaultValue = "1") int page,
                                 @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (!reports.open()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "신고를 사용하지 않습니다.");
        }
        return AppReportPage.of(reports.page(principal.getUserId(), page));
    }

    @GetMapping("/points")
    @Operation(summary = "내 포인트", description = "잔액, 곧 소멸할 포인트, 내역(새것부터)")
    public AppPointPage points(@RequestParam(defaultValue = "1") int page,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return AppPointPage.of(points.memberPage(principal.getUserId(), page));
    }

    @GetMapping("/articles")
    @Operation(summary = "내 글", description = "board: 게시판 id(없으면 전체), state: 그 게시판 글의 상태(응답 states의 key, 중고장터)")
    public AppActivityPage articles(@RequestParam(required = false) Long board,
                                    @RequestParam(required = false) String state, @RequestParam(defaultValue = "1") int page,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return AppActivityPage.of(activity.articles(authentication, principal.getUserId(), board, state, page));
    }

    @GetMapping("/comments")
    @Operation(summary = "내 댓글")
    public AppActivityPage comments(@RequestParam(required = false) Long board, @RequestParam(defaultValue = "1") int page,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return AppActivityPage.of(activity.comments(authentication, principal.getUserId(), board, page));
    }

    @GetMapping("/scraps")
    @Operation(summary = "스크랩 목록", description = "board: 게시판 id(없으면 전체), q: 글 제목 검색(띄어 쓴 낱말이 모두 든 제목, "
            + "50자까지; 게시판별 수도 검색 결과 기준)")
    public AppActivityPage scraps(@RequestParam(required = false) Long board, @RequestParam(required = false) String q,
                                  @RequestParam(defaultValue = "1") int page,
                                  @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return AppActivityPage.of(activity.scraps(authentication, principal.getUserId(), board, q, page));
    }

    @DeleteMapping("/scraps/{scrapId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "스크랩 지우기", description = "목록의 scrapId")
    public void deleteScrap(@PathVariable Long scrapId, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        scraps.remove(scrapId, principal.getUserId());
    }
}
