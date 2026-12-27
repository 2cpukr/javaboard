package com.javaboard.controller.app.board;

import com.javaboard.controller.board.WriteWaits;
import com.javaboard.dto.app.AppWait;
import com.javaboard.service.board.BoardAccess;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Asked by the app when 글쓰기 or 답글 is pressed and where a 한줄 board shows its box, so that a member who may not write
 * a post yet is told before writing it, as on the web ({@link WriteWaits}).
 */
@RestController
@RequestMapping(value = AppPostWaitController.PATH, produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Boards")
public class AppPostWaitController {

    /** Needs a signed-in member although it is a read under the boards (see SecurityConfig). */
    public static final String PATH = "/api/v1/boards/{code}/post-wait";

    private final BoardAccess access;
    private final WriteWaits waits;

    public AppPostWaitController(BoardAccess access, WriteWaits waits) {
        this.access = access;
        this.waits = waits;
    }

    @GetMapping
    @Operation(summary = "아직 글을 쓸 수 없는지", description = "작성 제한 중이면 까닭과 언제부터인지, 쓸 수 있으면 204")
    public ResponseEntity<AppWait> wait(@PathVariable String code, Authentication authentication) {
        var wait = AppWait.of(waits.post(access.permissions(authentication, access.open(code))));
        return wait == null ? ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build()
                : ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(wait);
    }
}
