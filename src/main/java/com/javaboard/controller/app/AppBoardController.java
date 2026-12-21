package com.javaboard.controller.app;

import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.app.AppArticlePage;
import com.javaboard.dto.app.AppArticleRequest;
import com.javaboard.dto.app.AppArticleView;
import com.javaboard.dto.app.AppBoardView;
import com.javaboard.dto.app.AppCreated;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.app.AppBoardViews;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.search.SearchQueries;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Boards and posts for the member app. The same rules as the board pages: the member ACL per board, secret posts,
 * banned words, writing limits and the post rules of {@link ArticleService}. Reading is open to visitors; writing
 * needs a signed-in member. A web editor board takes plain text from the app and the site makes its paragraphs.
 */
@RestController
@RequestMapping(value = "/api/v1/boards", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Boards", description = "회원 앱: 게시판, 글 목록·읽기·쓰기·수정·삭제")
public class AppBoardController {

    private final BoardAccess access;
    private final BoardSkins skins;
    private final ArticleQueryService articles;
    private final ArticleService service;
    private final AppBoardViews views;
    private final SearchQueries searchQueries;
    private final MemberDisplayNames names;
    private final AppForms forms;

    public AppBoardController(BoardAccess access, BoardSkins skins, ArticleQueryService articles, ArticleService service,
                              AppBoardViews views, SearchQueries searchQueries, AppForms forms,
                              MemberDisplayNames names) {
        this.names = names;
        this.forms = forms;
        this.access = access;
        this.skins = skins;
        this.articles = articles;
        this.service = service;
        this.views = views;
        this.searchQueries = searchQueries;
    }

    @GetMapping
    @Operation(summary = "게시판 목록", description = "목록을 볼 수 있는 게시판을 그룹별로")
    public List<BoardMenu> boards(Authentication authentication) {
        return access.menu(authentication);
    }

    @GetMapping("/{code}")
    @Operation(summary = "게시판 정보", description = "게시판 설정과 내 권한(글쓰기·댓글 버튼을 보일지). postForm이 false면 앱에서 글을 쓸 수 없는 게시판")
    public AppBoardView board(@PathVariable String code, Authentication authentication) {
        var board = access.open(code);
        var skin = skins.of(board.getSkin());
        return new AppBoardView(BoardSummary.of(board), access.permissions(authentication, board), skin.usesPostForm(),
                board.getSkin(), skin.fields(board, true).stream().map(AppBoardView.Field::of).toList());
    }

    @GetMapping("/{code}/articles")
    @Operation(summary = "글 목록", description = "page는 1부터. field(ALL, TITLE_CONTENT, TITLE, CONTENT, COMMENT, AUTHOR)와 q로 검색. "
            + "author(글쓴이 공개 ID, 글·댓글의 authorKey)를 주면 그 회원이 쓴 글(작성글 보기, field·q 대신), 없는 회원은 404")
    public AppArticlePage list(@PathVariable String code, @RequestParam(defaultValue = "1") int page,
                               @RequestParam(required = false) ArticleSearch.Field field,
                               @RequestParam(required = false) String q,
                               @RequestParam(required = false) String author,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                               HttpServletRequest request) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        if (board.getListScope() == ListScope.OWN && principal == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "로그인하면 내가 쓴 글을 볼 수 있습니다.");
        }
        var checked = author == null ? searchQueries.board(field, q)
                : searchQueries.board(ArticleSearch.Field.AUTHOR, names.nicknameByPublicId(author));
        if (checked.refusal() != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, checked.refusal());
        }
        var list = articles.list(board, page, checked.search(), userId(principal), permissions.manage());
        searchQueries.recordBoard(board.getId(), checked.search(), page, list.total(), request, authentication);
        var badges = skins.of(board.getSkin()).listExtras(board, list, permissions).get("rowBadges");
        var shown = views.page(board, authentication, checked.search().active(), list, userId(principal));
        return badges instanceof Map<?, ?> marks ? shown.withBadges(rowBadges(marks)) : shown;
    }

    @GetMapping("/{code}/articles/{id}")
    @Operation(summary = "글 보기", description = "글, 내 권한, 댓글, 첨부 파일(주소는 /api/v1/boards/..., 토큰으로 받음). 비밀글은 쓴 사람과 게시판 관리자만 봅니다(403)")
    public AppArticleView view(@PathVariable String code, @PathVariable Long id,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                               HttpServletRequest request) {
        var board = access.open(code);
        var readerKey = AppTokenAuthentication.sessionId(request).map(session -> "session:" + session)
                .orElse("address:" + request.getRemoteAddr());
        return views.view(board, id, userId(principal), access.permissions(authentication, board), readerKey);
    }

    @PostMapping(value = "/{code}/articles", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "글쓰기", description = "title, content(일반 텍스트), secret, notice(게시판 관리자), extras(스킨 칸)")
    public AppCreated write(@PathVariable String code, @RequestBody AppArticleRequest request,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return write(code, request, List.of(), principal, authentication);
    }

    @PostMapping(value = "/{code}/articles", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "글쓰기(첨부 파일과 함께)", description = "multipart: article(JSON, 글쓰기와 같은 칸)와 files(여러 개). "
            + "게시판의 첨부 규칙(개수·크기·종류)은 웹과 같고, 사진의 위치 정보(GPS)는 지워서 저장합니다.")
    public AppCreated writeWithFiles(@PathVariable String code, @RequestPart("article") AppArticleRequest request,
                                     @RequestPart(value = "files", required = false) List<MultipartFile> files,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return write(code, request, files, principal, authentication);
    }

    @PostMapping(value = "/{code}/articles/{id}/replies", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "답글 쓰기")
    public AppCreated reply(@PathVariable String code, @PathVariable Long id, @RequestBody AppArticleRequest request,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return reply(code, id, request, List.of(), principal, authentication);
    }

    @PostMapping(value = "/{code}/articles/{id}/replies", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "답글 쓰기(첨부 파일과 함께)", description = "multipart: article(JSON)와 files")
    public AppCreated replyWithFiles(@PathVariable String code, @PathVariable Long id,
                                     @RequestPart("article") AppArticleRequest request,
                                     @RequestPart(value = "files", required = false) List<MultipartFile> files,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return reply(code, id, request, files, principal, authentication);
    }

    @PutMapping(value = "/{code}/articles/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "글 수정", description = "쓴 사람만. removeFiles: 뗄 첨부 파일 id")
    public void edit(@PathVariable String code, @PathVariable Long id, @RequestBody AppArticleRequest request,
                     @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        edit(code, id, request, List.of(), principal, authentication);
    }

    @PutMapping(value = "/{code}/articles/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "글 수정(첨부 파일과 함께)", description = "multipart: article(JSON, removeFiles 포함)와 새 files")
    public void editWithFiles(@PathVariable String code, @PathVariable Long id,
                              @RequestPart("article") AppArticleRequest request,
                              @RequestPart(value = "files", required = false) List<MultipartFile> files,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        edit(code, id, request, files, principal, authentication);
    }

    private AppCreated write(String code, AppArticleRequest request, List<MultipartFile> files,
                             DatabaseUserPrincipal principal, Authentication authentication) {
        var board = skins.requirePostForm(access.open(code));
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return new AppCreated(service.write(board, principal.getUserId(), forms.checked(request.toForm(files)), permissions));
    }

    private AppCreated reply(String code, Long id, AppArticleRequest request, List<MultipartFile> files,
                             DatabaseUserPrincipal principal, Authentication authentication) {
        var board = skins.requirePostForm(access.open(code));
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.reply(), "이 게시판에 답글을 쓸 권한이 없습니다.");
        return new AppCreated(service.reply(board, id, principal.getUserId(), forms.checked(request.toForm(files)), permissions));
    }

    private void edit(String code, Long id, AppArticleRequest request, List<MultipartFile> files,
                      DatabaseUserPrincipal principal, Authentication authentication) {
        var board = skins.requirePostForm(access.openReadable(code, authentication));
        service.edit(board, id, principal.getUserId(), forms.checked(request.toForm(files)),
                access.permissions(authentication, board));
    }

    @DeleteMapping("/{code}/articles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "글 삭제", description = "쓴 사람이나 게시판 관리자. 답글이 있으면 409")
    public void delete(@PathVariable String code, @PathVariable Long id,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        service.delete(board, id, principal.getUserId(), access.permissions(authentication, board));
    }

    private static Long userId(DatabaseUserPrincipal principal) {
        return principal == null ? null : principal.getUserId();
    }

    /** The skin's list marks ({@code rowBadges} of its list extras), by post id. */
    private static Map<Long, RowBadge> rowBadges(Map<?, ?> shown) {
        var badges = new LinkedHashMap<Long, RowBadge>();
        shown.forEach((id, badge) -> {
            if (id instanceof Long post && badge instanceof RowBadge mark) {
                badges.put(post, mark);
            }
        });
        return badges;
    }
}
