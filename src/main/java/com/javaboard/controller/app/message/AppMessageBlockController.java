package com.javaboard.controller.app.message;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.message.BlockForm;
import com.javaboard.dto.message.BlockView;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.BlockLimits;
import com.javaboard.service.message.MessageBlockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The member's message block list in the app, the same as the web's (/my/blocks, 차단 관리): a blocked member cannot send
 * this member messages, and neither can this member send to them. Blocking follows the site's block rules
 * ({@link BlockLimits}); the app asks {@code /allowed} before offering "차단하기".
 */
@RestController
@RequestMapping(value = "/api/v1/messages/blocks", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Messages", description = "회원 앱: 쪽지함, 읽기, 보내기, 지우기")
public class AppMessageBlockController {

    private final MessageBlockService blocks;
    private final BlockLimits limits;
    private final CheckedForms forms;

    public AppMessageBlockController(MessageBlockService blocks, BlockLimits limits, CheckedForms forms) {
        this.blocks = blocks;
        this.limits = limits;
        this.forms = forms;
    }

    /**
     * Whether blocking is on at all, whether the member may block now (and that member, when given), the points a block
     * costs (0 when free) and the rules to show.
     */
    public record Allowed(boolean enabled, boolean allowed, int cost, List<String> rules) {
    }

    @GetMapping("/allowed")
    @Operation(summary = "지금 차단할 수 있는지", description = "member(회원 공개 ID)를 주면 그 회원도 따짐(관리자는 안 됨). "
            + "enabled는 차단 기능이 켜졌는지, cost는 한 명을 차단할 때 빠지는 포인트(0이면 없음), rules는 차단 조건 문구")
    public Allowed allowed(@RequestParam(required = false) String member,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var userId = principal.getUserId();
        boolean allowed = member == null ? limits.allows(userId) : limits.allows(userId, member);
        return new Allowed(limits.enabled(), allowed, limits.cost(), limits.ruleLines());
    }

    @GetMapping
    @Operation(summary = "쪽지 차단 목록", description = "새것부터")
    public List<BlockView> list(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return blocks.blocked(principal.getUserId());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "쪽지 차단", description = "{\"nickname\": \"...\"}; 이미 차단했으면 그대로. 없는 닉네임·자기 자신·관리자는 400, "
            + "차단 조건을 못 채우면 403")
    public List<BlockView> block(@RequestBody BlockForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var checked = forms.checked(form);
        blocks.block(principal.getUserId(), checked.getNickname(), checked.getReason());
        return blocks.blocked(principal.getUserId());
    }

    @DeleteMapping("/{member}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "쪽지 차단 풀기", description = "member는 차단 목록의 key(회원 공개 ID). 없는 값이면 그대로")
    public void unblock(@PathVariable String member, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        blocks.unblock(principal.getUserId(), member);
    }
}
