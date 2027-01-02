package com.javaboard.controller.app.board;

import com.javaboard.controller.board.WriteWaits;
import com.javaboard.dto.app.AppWait;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.point.WritePoints;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Asked by the app when 글쓰기 or 답글 is pressed and where a 한줄 board shows its box, so that a member who may not write
 * a post yet, or cannot pay for it, is told before writing it, as on the web ({@link WriteWaits}); and what the post takes.
 */
@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Boards")
public class AppPostWaitController {

    /** Needs a signed-in member although it is a read under the boards (see SecurityConfig). */
    public static final String PATH = "/api/v1/boards/{code}/post-wait";

    /** As {@link #PATH}. */
    public static final String COST_PATH = "/api/v1/boards/{code}/post-cost";

    @Schema(description = "새 글이나 답글에 무엇이 드는지")
    public record PostCost(@Schema(description = "예: 토큰 1,000개를 씁니다. 남은 토큰 3,000개") String note) {
    }

    private final BoardAccess access;
    private final WriteWaits waits;
    private final WritePoints points;

    public AppPostWaitController(BoardAccess access, WriteWaits waits, WritePoints points) {
        this.points = points;
        this.access = access;
        this.waits = waits;
    }

    @GetMapping(PATH)
    @Operation(summary = "아직 글을 쓸 수 없는지", description = "작성 제한 중이면 까닭과 언제부터인지, 글에 드는 포인트가 모자라면 얼마가 들고 얼마 있는지, 쓸 수 있으면 204")
    public ResponseEntity<AppWait> wait(@PathVariable String code, Authentication authentication) {
        var board = access.open(code);
        var wait = AppWait.of(waits.post(board, access.permissions(authentication, board)));
        return wait == null ? ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build()
                : ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(wait);
    }

    @GetMapping(COST_PATH)
    @Operation(summary = "글에 드는 것", description = "포인트가 드는 글을 포인트가 아닌 것으로도 낼 수 있는 회원에게 무엇이 나가는지 한 줄(웹의 글쓰기 버튼 옆과 같음), 할 말이 없으면 204")
    public ResponseEntity<PostCost> cost(@PathVariable String code, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return points.note(access.open(code), principal.getUserId(), new ArticleForm())
                .map(cost -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new PostCost(cost.text())))
                .orElseGet(() -> ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build());
    }
}
