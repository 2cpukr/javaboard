package com.javaboard.controller.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.PostNotice;
import com.javaboard.service.attachment.AttachmentQueryService;
import com.javaboard.service.board.BoardCategories;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.editor.EditorContentService;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.util.List;

/** The page new posts, replies and edits share ({@code board/write}): what {@link ArticleWriteController} shows on it. */
@Component
class PostFormPage {

    private static final String VIEW = "board/write";

    private final AttachmentQueryService attachments;
    private final EditorContentService editor;
    private final SkinFields skinFields;
    private final BoardCategories categories;

    PostFormPage(AttachmentQueryService attachments, EditorContentService editor, SkinFields skinFields,
                 BoardCategories categories) {
        this.attachments = attachments;
        this.editor = editor;
        this.skinFields = skinFields;
        this.categories = categories;
    }

    /** What the form page is for: its title and where it posts. */
    enum Mode {
        WRITE("글쓰기"), REPLY("답글 쓰기"), EDIT("글 수정");

        private final String title;

        Mode(String title) {
            this.title = title;
        }

        public String title() {
            return title;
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
        model.addAttribute("canNotice", permissions.manage() && firstPost);
        model.addAttribute("attachments", attachments.form(board, mode == Mode.EDIT ? id : null,
                mode == Mode.EDIT ? BoardPages.postPath(board.getCode(), id) : null));
        model.addAttribute("editor", editor.form(board, mode == Mode.EDIT ? id : null, form));
        model.addAttribute("categoryFields", firstPost ? categories.field(board).stream().toList() : List.of());
        model.addAttribute("skinFields", skinFields.of(board, firstPost));
        model.addAttribute("postNotice", PostNotice.of(board));
        return VIEW;
    }
}
