package com.javaboard.controller.app.board;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppArticlePage;
import com.javaboard.dto.app.AppArticleRequest;
import com.javaboard.dto.app.AppArticleView;
import com.javaboard.dto.app.AppBoardView;
import com.javaboard.dto.app.AppCreated;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.app.AppBoardViews;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.ListChoices;
import com.javaboard.service.board.PostLinks;
import com.javaboard.service.board.WritePlaces;
import com.javaboard.service.board.BoardCategories;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.boardtext.PostNotices;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.board.text.WriteTemplates;
import com.javaboard.service.post.PostLister;
import com.javaboard.service.request.RequestKeys;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;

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
    private final PostLister lister;
    private final ArticleService service;
    private final AppBoardViews views;
    private final SearchQueries searchQueries;
    private final MemberDisplayNames names;
    private final CheckedForms forms;
    private final RequestKeys once;
    private final BoardCategories categories;
    private final WritePlaces writePlaces;
    private final ListChoices choices;
    private final PostLinks links;
    private final PostNotices notices;

    public AppBoardController(BoardAccess access, BoardSkins skins, PostLister lister, ArticleService service,
                              AppBoardViews views, SearchQueries searchQueries, CheckedForms forms,
                              MemberDisplayNames names, RequestKeys once, BoardCategories categories,
                              WritePlaces writePlaces, ListChoices choices, PostLinks links,
                              PostNotices notices) {
        this.links = links;
        this.notices = notices;
        this.choices = choices;
        this.writePlaces = writePlaces;
        this.categories = categories;
        this.once = once;
        this.names = names;
        this.forms = forms;
        this.access = access;
        this.skins = skins;
        this.lister = lister;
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
    public AppBoardView board(@PathVariable String code, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                              Authentication authentication) {
        var board = access.open(code);
        var skin = skins.of(board.getSkin());
        var permissions = access.permissions(authentication, board);
        return new AppBoardView(BoardSummary.of(board), permissions, skin.usesPostForm(),
                board.getSkin(), AppBoardView.fields(categories.field(board), skin.fields(board, true)),
                categories.of(board), lister.offersPhotos(board), WriteTemplates.startingContent(board),
                board.getEditor().isRich(), permissions.read() || permissions.write() ? notices.of(board) : null,
                skin.states().stream().findFirst().orElse(null), skin.sellerGroup(board) != null, choices.of(board, userId(principal)),
                board.getAttachments().enabled() ? board.getAttachments().maxCount() : 0,
                writePlaces.afterSignIn(board, permissions, userId(principal)) != null, links.withoutSummary(board).orElse(null));
    }

    @PutMapping(value = "/{code}/list-choice", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "목록의 체크 버튼 기억", description = "켠 것을 회원별로 기억함(게시판 정보의 listChoice, 웹과 함께 씀). "
            + "목록은 바뀌지 않으므로 글 목록에 state·general을 따로 보냄")
    public void keepChoice(@PathVariable String code, @RequestBody ListChoice choice,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        choices.keep(board, principal.getUserId(), choice);
    }

    @GetMapping("/{code}/articles")
    @Operation(summary = "글 목록", description = "page는 1부터. field(ALL, TITLE_CONTENT, TITLE, CONTENT, COMMENT, AUTHOR)와 q로 검색(글을 읽을 권한이 없으면 제목과 글쓴이만 찾음). "
            + "author(글쓴이 공개 ID, 글·댓글의 authorKey)를 주면 그 회원이 쓴 글(작성글 보기, field·q 대신), 없는 회원은 404. "
            + "category(게시판 정보의 categories의 id)를 주면 그 카테고리의 글만. "
            + "photos=true면 사진이 있는 글만(게시판 정보의 photoFilter가 true일 때, 공지는 빠짐). "
            + "state(게시판 정보의 openState의 key)를 주면 그 상태의 글만(중고장터의 판매중). "
            + "general=true면 판매자 그룹이 아닌 회원의 글만(게시판 정보의 sellerFilter가 true일 때)")
    public AppArticlePage list(@PathVariable String code, @RequestParam(defaultValue = "1") int page,
                               @RequestParam(required = false) ArticleSearch.Field field,
                               @RequestParam(required = false) String q,
                               @RequestParam(required = false) String author,
                               @RequestParam(required = false) Long category,
                               @RequestParam(defaultValue = "false") boolean photos,
                               @RequestParam(required = false) String state,
                               @RequestParam(defaultValue = "false") boolean general,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                               HttpServletRequest request) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        if (PostLister.signInFirst(board, userId(principal))) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "로그인하면 내가 쓴 글을 볼 수 있습니다.");
        }
        var checked = author == null ? searchQueries.board(field, q)
                : searchQueries.board(ArticleSearch.Field.AUTHOR, names.nicknameByPublicId(author));
        if (checked.refusal() != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, checked.refusal());
        }
        var listed = lister.list(board, permissions, page, checked, category, photos, new ListChoice(state, general), userId(principal));
        lister.record(board, listed, page, request, authentication);
        var badges = new HashMap<>(listed.badges());
        badges.putAll(skins.of(board.getSkin()).columnBadges(board, listed.list()));
        return views.page(board, authentication, permissions, checked.search().active() || !listed.list().search().withNotices(), listed.list(), userId(principal))
                .withBadges(badges);
    }

    @GetMapping("/{code}/articles/{id}")
    @Operation(summary = "글 보기", description = "글, 내 권한, 댓글, 첨부 파일(주소는 /api/v1/boards/..., 토큰으로 받음). 비밀글은 글쓴이와 게시판 관리자만 봅니다(403)")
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
    @Operation(summary = "글쓰기", description = "title, content(일반 텍스트), secret, notice(게시판 관리자), extras(스킨 칸)." + RequestKeys.DOCS)
    public AppCreated write(@PathVariable String code, @RequestBody AppArticleRequest request,
                            @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return write(code, request, List.of(), key, principal, authentication);
    }

    @PostMapping(value = "/{code}/articles", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "글쓰기(첨부 파일과 함께)", description = "multipart: article(JSON, 글쓰기와 같은 칸)와 files(여러 개). "
            + "게시판의 첨부 규칙(개수·크기·종류)은 웹과 같고, 사진의 위치 정보(GPS)는 지워서 저장합니다." + RequestKeys.DOCS)
    public AppCreated writeWithFiles(@PathVariable String code, @RequestPart("article") AppArticleRequest request,
                                     @RequestPart(value = "files", required = false) List<MultipartFile> files,
                                     @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return write(code, request, files, key, principal, authentication);
    }

    @PostMapping(value = "/{code}/articles/{id}/replies", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "답글 쓰기", description = "글쓰기와 같은 칸." + RequestKeys.DOCS)
    public AppCreated reply(@PathVariable String code, @PathVariable Long id, @RequestBody AppArticleRequest request,
                            @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return reply(code, id, request, List.of(), key, principal, authentication);
    }

    @PostMapping(value = "/{code}/articles/{id}/replies", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "답글 쓰기(첨부 파일과 함께)", description = "multipart: article(JSON)와 files." + RequestKeys.DOCS)
    public AppCreated replyWithFiles(@PathVariable String code, @PathVariable Long id,
                                     @RequestPart("article") AppArticleRequest request,
                                     @RequestPart(value = "files", required = false) List<MultipartFile> files,
                                     @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return reply(code, id, request, files, key, principal, authentication);
    }

    @PutMapping(value = "/{code}/articles/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "글 수정", description = "글쓴이만. removeFiles: 뗄 첨부 파일 id")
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

    private AppCreated write(String code, AppArticleRequest request, List<MultipartFile> files, String key,
                             DatabaseUserPrincipal principal, Authentication authentication) {
        var board = skins.requirePostForm(access.open(code));
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        var form = forms.checked(request.toForm(files));
        return once.once(principal.getUserId(), key, "article:" + board.getCode(), AppCreated.class, () ->
                new AppCreated(service.write(board, principal.getUserId(), form, permissions)));
    }

    private AppCreated reply(String code, Long id, AppArticleRequest request, List<MultipartFile> files, String key,
                             DatabaseUserPrincipal principal, Authentication authentication) {
        var board = skins.requirePostForm(access.open(code));
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.reply(), "이 게시판에 답글을 쓸 권한이 없습니다.");
        var form = forms.checked(request.toForm(files));
        return once.once(principal.getUserId(), key, "reply:" + board.getCode() + ":" + id, AppCreated.class, () ->
                new AppCreated(service.reply(board, id, principal.getUserId(), form, permissions)));
    }

    private void edit(String code, Long id, AppArticleRequest request, List<MultipartFile> files,
                      DatabaseUserPrincipal principal, Authentication authentication) {
        var board = skins.requirePostForm(access.openReadable(code, authentication));
        service.edit(board, id, principal.getUserId(), forms.checked(request.toForm(files)),
                access.permissions(authentication, board));
    }

    @DeleteMapping("/{code}/articles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "글 삭제", description = "글쓴이나 게시판 관리자. 답글이 있으면 409")
    public void delete(@PathVariable String code, @PathVariable Long id,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        service.delete(board, id, principal.getUserId(), access.permissions(authentication, board));
    }

    private static Long userId(DatabaseUserPrincipal principal) {
        return principal == null ? null : principal.getUserId();
    }
}
