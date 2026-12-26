package com.javaboard.controller.app;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.app.AppDone;
import com.javaboard.dto.giveaway.GiveawayForm;
import com.javaboard.dto.giveaway.GiveawayView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.giveaway.GiveawayEntryService;
import com.javaboard.service.giveaway.GiveawayQueryService;
import com.javaboard.service.giveaway.GiveawayService;
import com.javaboard.service.giveaway.GiveawaySettings;
import com.javaboard.service.point.PointSettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A post's giveaway (나눔 신청) in the app, as on the web (GiveawayController): its author makes it and calls it off
 * before the draw; members apply and withdraw. Answers carry the giveaway as the member now sees it.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}/articles/{id}/giveaway", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Giveaways", description = "회원 앱: 글의 나눔 신청")
public class AppGiveawayController {

    /** Needs a signed-in member although it is a read under the boards (see SecurityConfig). */
    public static final String FORM_PATH = "/api/v1/boards/*/articles/*/giveaway/form";

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final GiveawayService giveaways;
    private final GiveawayQueryService query;
    private final GiveawayEntryService entries;
    private final CheckedForms forms;
    private final PointSettings points;
    private final GiveawaySettings settings;

    public AppGiveawayController(BoardAccess access, ArticleQueryService articles, GiveawayService giveaways,
                                 GiveawayQueryService query, GiveawayEntryService entries, CheckedForms forms,
                                 PointSettings points, GiveawaySettings settings) {
        this.access = access;
        this.articles = articles;
        this.giveaways = giveaways;
        this.query = query;
        this.entries = entries;
        this.forms = forms;
        this.points = points;
        this.settings = settings;
    }

    /** What the form needs to know: whether points are used, their limits and the share the others pay. */
    public record GiveawayLimits(int maxWinners, boolean pointsOn, int feePercent, long maxCost) {
    }

    @GetMapping("/form")
    @Operation(summary = "나눔 만들기 값", description = "내 글에 나눔을 만들 수 있을 때만(아니면 거부 이유). "
            + "pointsOn이 false면 포인트 칸(costPoints, minPoints)을 쓰지 않음")
    public GiveawayLimits form(@PathVariable String code, @PathVariable Long id,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        giveaways.requireNew(access.openReadable(code, authentication), id, principal.getUserId());
        return new GiveawayLimits(GiveawayForm.MAX_WINNERS, points.enabled(), settings.feePercent(), settings.maxCost());
    }

    @GetMapping
    @Operation(summary = "나눔 보기", description = "방법, 인원, 기간, 포인트, 신청 조건, 신청한 사람 수(누구인지는 없음), "
            + "내 신청·당첨, 할 수 있는 일(canApply 등), 추첨 뒤 당첨자")
    public GiveawayView view(@PathVariable String code, @PathVariable Long id,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        var giveaway = giveaway(board, id, principal == null ? null : principal.getUserId(), authentication);
        if (giveaway == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "나눔을 찾을 수 없습니다.");
        }
        return giveaway;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "나눔 만들기", description = "내 글에. method(FIRST_COME|RANDOM|LADDER), winners, ladderResults(LADDER만, 한 줄에 하나씩 2~10개), startsAt·endsAt"
            + "(yyyy-MM-ddTHH:mm, 서비스 시간대, 시작이 비면 지금), costPoints, 조건 minJoinDays·minPoints·minArticles·"
            + "minComments 중 하나 이상. 만든 뒤에는 바꿀 수 없음")
    public AppDone<GiveawayView> create(@PathVariable String code, @PathVariable Long id,
                                        @RequestBody GiveawayForm form,
                                        @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                        Authentication authentication) {
        var board = access.openReadable(code, authentication);
        try {
            giveaways.create(board, id, principal.getUserId(), forms.checked(form));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 글에는 이미 나눔이 있습니다.");
        }
        return done(board, id, principal, authentication, "나눔을 만들었습니다.");
    }

    @PostMapping("/apply")
    @Operation(summary = "나눔 신청", description = "한 번만. 조건이 안 되거나 포인트가 모자라면 409(detail에 이유)")
    public AppDone<GiveawayView> apply(@PathVariable String code, @PathVariable Long id,
                                       @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                       Authentication authentication) {
        var board = access.open(code);
        String message;
        try {
            message = entries.apply(board, id, principal.getUserId(), access.permissions(authentication, board));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, GiveawayEntryService.ALREADY_APPLIED);
        }
        return done(board, id, principal, authentication, message);
    }

    @PostMapping("/withdraw")
    @Operation(summary = "나눔 신청 취소", description = "신청을 받는 동안만")
    public AppDone<GiveawayView> withdraw(@PathVariable String code, @PathVariable Long id,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                          Authentication authentication) {
        var board = access.open(code);
        var message = entries.withdraw(board, id, principal.getUserId(), access.permissions(authentication, board));
        return done(board, id, principal, authentication, message);
    }

    @PostMapping("/cancel")
    @Operation(summary = "나눔 취소", description = "글쓴이만, 당첨자가 정해지기 전. 신청한 사람이 없으면 나눔이 지워져 다시 만들 수 있음")
    public AppDone<GiveawayView> cancel(@PathVariable String code, @PathVariable Long id,
                                        @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                        Authentication authentication) {
        var board = access.openReadable(code, authentication);
        giveaways.cancel(board, id, principal.getUserId());
        return done(board, id, principal, authentication, "나눔을 취소했습니다.");
    }

    private AppDone<GiveawayView> done(Board board, Long id, DatabaseUserPrincipal principal,
                                       Authentication authentication, String message) {
        return new AppDone<>(message, giveaway(board, id, principal.getUserId(), authentication));
    }

    /** The giveaway as this member sees it ({@code null} when the post has none). */
    private GiveawayView giveaway(Board board, Long id, Long memberId, Authentication authentication) {
        var permissions = access.permissions(authentication, board);
        var article = articles.findVisible(board, id, memberId, permissions.manage());
        return query.panel(id, memberId, memberId != null && article.isWrittenBy(memberId), permissions);
    }
}
