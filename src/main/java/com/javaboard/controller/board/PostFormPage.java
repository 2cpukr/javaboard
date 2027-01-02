package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.point.WriteCost;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.SignedInMember;
import com.javaboard.service.attachment.AttachmentQueryService;
import com.javaboard.service.board.BoardCategories;
import com.javaboard.service.board.OwnPosts;
import com.javaboard.service.board.PostLinks;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.boardtext.PostNotices;
import com.javaboard.service.editor.EditorContentService;
import com.javaboard.service.point.WritePoints;
import com.javaboard.service.web.ProductLinks;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;

import java.util.List;
import java.util.function.Supplier;

/**
 * The page new posts, replies and edits share ({@code board/write}): what {@link ArticleWriteController} and
 * {@link MarketRelistController} show on it.
 */
@Component
class PostFormPage {

    private static final String VIEW = "board/write";

    private final AttachmentQueryService attachments;
    private final EditorContentService editor;
    private final SkinFields skinFields;
    private final BoardCategories categories;
    private final ProductLinks products;
    private final WritePoints writePoints;
    private final PostLinks links;
    private final PostNotices notices;

    PostFormPage(AttachmentQueryService attachments, EditorContentService editor, SkinFields skinFields,
                 BoardCategories categories, ProductLinks products, WritePoints writePoints, PostLinks links,
                              PostNotices notices) {
        this.links = links;
        this.notices = notices;
        this.writePoints = writePoints;
        this.products = products;
        this.attachments = attachments;
        this.editor = editor;
        this.skinFields = skinFields;
        this.categories = categories;
    }

    /** What the form page is for: its title and where it posts. */
    enum Mode {
        WRITE("글쓰기"), REPLY("답글 쓰기"), EDIT("글 수정"),
        /** A new post filled in with a closed trade's ({@link MarketRelistController}). */
        RELIST("끌어 올리기");

        private final String title;

        Mode(String title) {
            this.title = title;
        }

        public String title() {
            return title;
        }

        /** Whether the form starts with the text and files of the post it is opened from. */
        private boolean fromPost() {
            return this == EDIT || this == RELIST;
        }
    }

    /** The form page; the notice box is offered to board managers on a first post. */
    String show(Model model, Board board, BoardPermissions permissions, Mode mode, Long id, boolean firstPost,
                ArticleForm form) {
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("mode", mode);
        model.addAttribute("articleId", id);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", form);
        }
        if (board.sharesSecretPosts() && !model.containsAttribute("secretReaders")) {
            model.addAttribute("secretReaders", OwnPosts.AUTHOR_ONLY); // nobody commented on a new post
        }
        model.addAttribute("canNotice", permissions.manage() && firstPost);
        var source = mode.fromPost() ? id : null;
        model.addAttribute("attachments", attachments.form(board, source,
                source == null ? null : BoardPages.postPath(board.getCode(), id)));
        model.addAttribute("editor", editor.form(board, source, form));
        model.addAttribute("noSummarySites", links.withoutSummary(board).orElse(null));
        model.addAttribute("categoryFields", firstPost ? categories.field(board).stream().toList() : List.of());
        model.addAttribute("skinFields", skinFields.of(board, firstPost));
        model.addAttribute("postNotice", notices.of(board));
        if (mode != Mode.EDIT) {
            model.addAttribute("writeCost", writeCost(board, mode == Mode.RELIST ? id : null));
        }
        return VIEW;
    }

    /** The line beside the button where another payment than points says one, {@code null} otherwise. */
    private WriteCost writeCost(Board board, Long startedFrom) {
        var form = new ArticleForm();
        form.startFrom(startedFrom);
        return SignedInMember.id().flatMap(member -> writePoints.note(board, member, form)).orElse(null);
    }

    /** Saves and goes to the post, or shows the form again with what was entered and why it was refused. */
    String submit(BindingResult result, Model model, Board board, BoardPermissions permissions, Mode mode,
                          Long id, boolean firstPost, ArticleForm form, Supplier<Long> save) {
        if (!result.hasErrors()) {
            products.replaceIn(form);
            try {
                return "redirect:/boards/" + board.getCode() + "/" + save.get();
            } catch (BusinessException e) {
                if (!FormErrors.shownOnForm(e)) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        return show(model, board, permissions, mode, id, firstPost, form);
    }
}
