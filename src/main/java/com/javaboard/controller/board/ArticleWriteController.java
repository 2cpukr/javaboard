package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.board.PostFormPage.Mode;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.CategoryField;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardCategories;
import com.javaboard.service.board.ReplyQuotes;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.board.text.WriteTemplates;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.function.Supplier;

/**
 * Writing on a board, for signed-in members only (SecurityConfig): new posts, replies and edits share one form page
 * ({@code board/write}); delete and notice are buttons on the post. Board permissions are checked here, rules about
 * the post itself by {@link ArticleService}.
 */
@SitePage
public class ArticleWriteController {

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final ArticleService service;
    private final SkinFields skinFields;
    private final BoardSkins skins;
    private final BoardCategories categories;
    private final ReplyQuotes quotes;
    private final PostFormPage page;

    public ArticleWriteController(BoardAccess access, ArticleQueryService articles, ArticleService service,
                                  SkinFields skinFields, BoardSkins skins, BoardCategories categories,
                                  ReplyQuotes quotes, PostFormPage page) {
        this.quotes = quotes;
        this.page = page;
        this.categories = categories;
        this.skins = skins;
        this.skinFields = skinFields;
        this.access = access;
        this.articles = articles;
        this.service = service;
    }

    @GetMapping("/boards/{code}/write")
    public String writeForm(@PathVariable String code, Authentication authentication, Model model) {
        var board = writable(code, authentication);
        var form = new ArticleForm("", WriteTemplates.startingContent(board), false);
        form.setExtras(skins.of(board.getSkin()).startingExtras(board));
        return page.show(model, board, access.permissions(authentication, board), Mode.WRITE, null, true, form);
    }

    @PostMapping("/boards/{code}/write")
    public String write(@PathVariable String code, @Valid @ModelAttribute("form") ArticleForm form, BindingResult result,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var board = writable(code, authentication);
        var permissions = access.permissions(authentication, board);
        return submit(result, model, board, permissions, Mode.WRITE, null, true, form,
                () -> service.write(board, principal.getUserId(), form, permissions));
    }

    @GetMapping("/boards/{code}/{id}/reply")
    public String replyForm(@PathVariable String code, @PathVariable Long id,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                            Model model) {
        var board = withPostPages(access.open(code));
        var permissions = access.permissions(authentication, board);
        var parent = answerable(board, id, principal, permissions, model);
        return page.show(model, board, permissions, Mode.REPLY, id, false, new ArticleForm(replyTitle(parent.getTitle()), "", false));
    }

    @PostMapping("/boards/{code}/{id}/reply")
    public String reply(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute("form") ArticleForm form,
                        BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                        Authentication authentication, Model model) {
        var board = withPostPages(access.open(code));
        var permissions = access.permissions(authentication, board);
        // Checked before the form's own errors: the page they are shown on names the post.
        answerable(board, id, principal, permissions, model);
        return submit(result, model, board, permissions, Mode.REPLY, id, false, form,
                () -> service.reply(board, id, principal.getUserId(), form, permissions));
    }

    @GetMapping("/boards/{code}/{id}/edit")
    public String editForm(@PathVariable String code, @PathVariable Long id,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var board = withPostPages(readable(code, authentication));
        var article = articles.find(board, id);
        service.requireEditable(board, article, principal.getUserId());
        var form = new ArticleForm(article.getTitle(), article.getContent(), article.isNotice());
        form.setSecret(article.isSecret());
        form.setExtras(skinFields.formValues(board, article.getExtras()));
        form.getExtras().put(CategoryField.NAME, categories.nameOf(board, article).orElse(""));
        return page.show(model, board, access.permissions(authentication, board), Mode.EDIT, id, article.isFirstPost(), form);
    }

    @PostMapping("/boards/{code}/{id}/edit")
    public String edit(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute("form") ArticleForm form,
                       BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       Authentication authentication, Model model) {
        var board = withPostPages(readable(code, authentication));
        var permissions = access.permissions(authentication, board);
        var article = articles.head(board, id);
        // Checked before the form's own errors: the page they are shown on has the post's stored text and files.
        service.requireEditable(board, article, principal.getUserId());
        return submit(result, model, board, permissions, Mode.EDIT, id, article.isFirstPost(), form, () -> {
            service.edit(board, id, principal.getUserId(), form, permissions);
            return id;
        });
    }

    @PostMapping("/boards/{code}/{id}/delete")
    public String delete(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "1") int page,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = readable(code, authentication);
        service.delete(board, id, principal.getUserId(), access.permissions(authentication, board));
        // A 한줄 line's delete sends the list page it was on, to stay there.
        return "redirect:/boards/" + board.getCode() + "?deleted" + (page > 1 ? "&page=" + page : "");
    }

    /** The button as the page's script sends it: a post that cannot be deleted stays open, with the reason beside it. */
    @PostMapping(value = "/boards/{code}/{id}/delete", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<ActAnswer> deleteInPlace(@PathVariable String code, @PathVariable Long id,
                                                   @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                   Authentication authentication) {
        return ActAnswer.of(() -> {
            var board = readable(code, authentication);
            service.delete(board, id, principal.getUserId(), access.permissions(authentication, board));
            return "글을 삭제했습니다.";
        });
    }

    @PostMapping("/boards/{code}/{id}/notice")
    public String notice(@PathVariable String code, @PathVariable Long id, @RequestParam boolean notice,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = readable(code, authentication);
        service.markNotice(board, id, principal.getUserId(), notice, access.permissions(authentication, board));
        return "redirect:/boards/" + board.getCode() + "/" + id;
    }

    /** A board manager makes the post secret or not (the 비밀글로 / 비밀글 해제 button). */
    @PostMapping("/boards/{code}/{id}/secret")
    public String secret(@PathVariable String code, @PathVariable Long id, @RequestParam boolean secret,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        service.markSecret(board, id, principal.getUserId(), secret,
                access.permissions(authentication, board, id).moderate());
        return "redirect:/boards/" + board.getCode() + "/" + id;
    }

    /**
     * The post a reply is for, its text on the form page to put in; refused (403) when the viewer may not
     * open it or answer it.
     */
    private Article answerable(Board board, Long id, DatabaseUserPrincipal principal, BoardPermissions permissions,
                               Model model) {
        BoardAccess.require(permissions.reply(), "이 게시판에 답글을 쓸 권한이 없습니다.");
        var parent = articles.findVisible(board, id, BoardPages.userId(principal), permissions.manage());
        BoardAccess.require(ArticleQueryService.canReply(board, parent, permissions), "이 글에는 답글을 쓸 수 없습니다.");
        model.addAttribute("quote", quotes.of(board, parent, BoardPages.userId(principal), permissions));
        return parent;
    }

    /** The post form pages are for boards whose skin uses them ({@link BoardSkins#requirePostForm}). */
    private Board withPostPages(Board board) {
        return skins.requirePostForm(board);
    }

    private Board readable(String code, Authentication authentication) {
        return access.openReadable(code, authentication);
    }

    private Board writable(String code, Authentication authentication) {
        var board = withPostPages(access.open(code));
        BoardAccess.require(access.permissions(authentication, board).write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return board;
    }

    /** Saves and goes to the post, or shows the form again with what was entered and why it was refused. */
    private String submit(BindingResult result, Model model, Board board, BoardPermissions permissions, Mode mode,
                          Long id, boolean firstPost, ArticleForm form, Supplier<Long> save) {
        if (!result.hasErrors()) {
            try {
                return "redirect:/boards/" + board.getCode() + "/" + save.get();
            } catch (BusinessException e) {
                if (!FormErrors.shownOnForm(e)) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        return page.show(model, board, permissions, mode, id, firstPost, form);
    }

    private static String replyTitle(String title) {
        var reply = title.startsWith("Re: ") ? title : "Re: " + title;
        return reply.length() > 200 ? reply.substring(0, 200) : reply;
    }
}
