package com.javaboard.controller.app.board;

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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * A post's giveaway (추첨) in the app, as on the web (GiveawayController): made with the post, its
 * author changes it for a while and calls it off before the draw; members apply and withdraw. Answers carry the giveaway as the member now sees it.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Giveaways", description = "회원 앱: 글의 추첨 신청")
public class AppGiveawayController {

    /** Needs a signed-in member although it is a read under the boards (see SecurityConfig). */
    public static final String FORM_PATH = "/api/v1/boards/*/articles/*/giveaway/form";
    public static final String LIMITS_PATH = "/api/v1/boards/*/giveaway/limits";

    private static final String POST_GIVEAWAY = "/articles/{id}/giveaway";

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
    public record GiveawayLimits(int maxWinners, int minLanes, int maxLanes, boolean pointsOn, int feePercent, long maxCost) {
    }

    @GetMapping("/giveaway/limits")
    @Operation(summary = "추첨 넣기 값", description = "글을 쓸 수 있는 게시판에서. pointsOn이 false면 포인트 칸(costPoints, minPoints)을 쓰지 않음")
    public GiveawayLimits limits(@PathVariable String code, Authentication authentication) {
        access.openWritable(code, authentication);
        return new GiveawayLimits(GiveawayForm.MAX_WINNERS, GiveawayForm.MIN_LANES, GiveawayForm.MAX_LANES,
                points.enabled(), settings.feePercent(), settings.maxCost());
    }

    @GetMapping(POST_GIVEAWAY + "/form")
    @Operation(summary = "추첨 수정 값", description = "글쓴이만, 신청한 회원이 없고 고칠 수 있는 시간(사이트 설정 poll.edit_minutes) 안일 때만(아니면 거부 이유)")
    public GiveawayForm form(@PathVariable String code, @PathVariable Long id,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return giveaways.editing(access.openReadable(code, authentication), id, principal.getUserId());
    }

    @PutMapping(value = POST_GIVEAWAY, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "추첨 수정", description = "글쓰기의 giveaway와 같은 값. 수정 값 조회에서 받은 shown을 함께 보내면 "
            + "그사이 바뀐 것은 저장하지 않습니다(409)")
    public AppDone<GiveawayView> edit(@PathVariable String code, @PathVariable Long id, @RequestBody GiveawayForm form,
                                      @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                      Authentication authentication) {
        var board = access.openReadable(code, authentication);
        giveaways.edit(board, id, principal.getUserId(), forms.checked(form));
        return done(board, id, principal, authentication, "추첨을 수정했습니다.");
    }

    @PostMapping(POST_GIVEAWAY + "/apply")
    @Operation(summary = "추첨 신청", description = "한 번만. 조건이 안 되거나 포인트가 모자라면 409(detail에 이유). "
            + "사다리는 lane에 시작 자리(0부터)를 보냄, 이미 찬 자리면 409, 안 보내면 빈 자리 아무 데나")
    public AppDone<GiveawayView> apply(@PathVariable String code, @PathVariable Long id,
                                       @RequestParam(required = false) Integer lane,
                                       @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                       Authentication authentication) {
        var board = access.open(code);
        String message;
        try {
            message = entries.apply(board, id, principal.getUserId(), lane, access.permissions(authentication, board));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, GiveawayEntryService.ALREADY_APPLIED);
        }
        return done(board, id, principal, authentication, message);
    }

    @PostMapping(POST_GIVEAWAY + "/withdraw")
    @Operation(summary = "추첨 신청 취소", description = "신청을 받는 동안만")
    public AppDone<GiveawayView> withdraw(@PathVariable String code, @PathVariable Long id,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                          Authentication authentication) {
        var board = access.open(code);
        var message = entries.withdraw(board, id, principal.getUserId(), access.permissions(authentication, board));
        return done(board, id, principal, authentication, message);
    }

    @PostMapping(POST_GIVEAWAY + "/cancel")
    @Operation(summary = "추첨 취소", description = "글쓴이만, 당첨자가 정해지기 전. 추첨은 취소됨(CANCELED)으로 남음")
    public AppDone<GiveawayView> cancel(@PathVariable String code, @PathVariable Long id,
                                        @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                        Authentication authentication) {
        var board = access.openReadable(code, authentication);
        giveaways.cancel(board, id, principal.getUserId());
        return done(board, id, principal, authentication, "추첨을 취소했습니다.");
    }

    private AppDone<GiveawayView> done(Board board, Long id, DatabaseUserPrincipal principal,
                                       Authentication authentication, String message) {
        return new AppDone<>(message, giveaway(board, id, principal.getUserId(), authentication));
    }

    /** The giveaway as this member sees it ({@code null} when the post has none). */
    private GiveawayView giveaway(Board board, Long id, Long memberId, Authentication authentication) {
        var permissions = access.permissions(authentication, board);
        var article = articles.findVisible(board, id, memberId, permissions.manage());
        return query.panel(id, memberId, article.isWrittenBy(memberId), permissions);
    }
}
