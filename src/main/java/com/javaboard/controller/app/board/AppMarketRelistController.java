package com.javaboard.controller.app.board;

import com.javaboard.controller.board.WriteWaits;
import com.javaboard.service.request.CheckedForms;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.app.AppArticleRequest;
import com.javaboard.dto.app.AppCreated;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.market.MarketRelisting;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 끌어 올리기 of a 중고장터 post in the app, as the web's form page does it ({@link MarketRelisting}). */
@RestController
@RequestMapping(value = AppMarketRelistController.PATH, produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Board skins")
public class AppMarketRelistController {

    /** Needs a signed-in member although it has a read under the boards (see SecurityConfig). */
    public static final String PATH = "/api/v1/boards/{code}/articles/{id}/relist";

    @Schema(description = "끌어 올리는 글쓰기 위에 보일 안내(드는 포인트 포함)")
    public record RelistNote(String note) {
    }

    private final BoardAccess access;
    private final MarketRelisting relisting;
    private final CheckedForms forms;
    private final RequestKeys once;
    private final WriteWaits waits;

    public AppMarketRelistController(BoardAccess access, MarketRelisting relisting, CheckedForms forms, RequestKeys once,
                                     WriteWaits waits) {
        this.waits = waits;
        this.access = access;
        this.relisting = relisting;
        this.forms = forms;
        this.once = once;
    }

    @GetMapping
    @Operation(summary = "중고장터: 끌어 올리기 안내", description = "글쓴이가 글을 지금 끌어 올릴 수 있으면 안내 문구, 아니면 409(작성 제한은 429, 게시판이 정한 회원그룹이 아니면 403)와 까닭. "
            + "쓰기 화면은 그 글의 제목·내용·첨부(글 수정과 같은 값)로 채움")
    public RelistNote note(@PathVariable String code, @PathVariable Long id,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = writable(code, authentication);
        waits.requirePostOpen(access.permissions(authentication, board));
        relisting.form(board, id, principal.getUserId());
        return new RelistNote(relisting.fullNote(board, id, principal.getUserId()));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "중고장터: 끌어 올리기", description = "글쓰기와 같은 칸으로 새 글을 씀. 지난 글의 첨부는 removeFiles에 든 것만 빼고 "
            + "복사됨. 포인트는 게시판 스킨 설정의 끌어 올리기 포인트." + RequestKeys.DOCS)
    public AppCreated relist(@PathVariable String code, @PathVariable Long id, @RequestBody AppArticleRequest request,
                             @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return relist(code, id, request, List.of(), key, principal, authentication);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "중고장터: 끌어 올리기(새 첨부 파일과 함께)", description = "multipart: article(JSON)와 files." + RequestKeys.DOCS)
    public AppCreated relistWithFiles(@PathVariable String code, @PathVariable Long id,
                                      @RequestPart("article") AppArticleRequest request,
                                      @RequestPart(value = "files", required = false) List<MultipartFile> files,
                                      @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                      @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                      Authentication authentication) {
        return relist(code, id, request, files, key, principal, authentication);
    }

    private AppCreated relist(String code, Long id, AppArticleRequest request, List<MultipartFile> files, String key,
                              DatabaseUserPrincipal principal, Authentication authentication) {
        var board = writable(code, authentication);
        var permissions = access.permissions(authentication, board);
        var form = forms.checked(request.toForm(files));
        return once.once(principal.getUserId(), key, "relist:" + board.getCode() + ":" + id, AppCreated.class, () ->
                new AppCreated(relisting.relist(board, id, principal.getUserId(), form, permissions)));
    }

    private Board writable(String code, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        BoardAccess.require(access.permissions(authentication, board).write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return board;
    }
}
