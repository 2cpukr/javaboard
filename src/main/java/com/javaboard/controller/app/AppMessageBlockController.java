package com.javaboard.controller.app;

import com.javaboard.dto.message.BlockForm;
import com.javaboard.dto.message.BlockView;
import com.javaboard.security.DatabaseUserPrincipal;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The member's message block list in the app, the same as the web's (/my/blocks, 차단 관리): a blocked member cannot send
 * this member messages, and neither can this member send to them.
 */
@RestController
@RequestMapping(value = "/api/v1/messages/blocks", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Messages", description = "회원 앱: 쪽지함, 읽기, 보내기, 지우기")
public class AppMessageBlockController {

    private final MessageBlockService blocks;
    private final AppForms forms;

    public AppMessageBlockController(MessageBlockService blocks, AppForms forms) {
        this.blocks = blocks;
        this.forms = forms;
    }

    @GetMapping
    @Operation(summary = "쪽지 차단 목록", description = "새것부터")
    public List<BlockView> list(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return blocks.blocked(principal.getUserId());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "쪽지 차단", description = "{\"nickname\": \"...\"}; 이미 차단했으면 그대로. 없는 닉네임·자기 자신은 400")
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
