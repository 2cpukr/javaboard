package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;

/**
 * Published by {@link ArticleService} in its transaction once a post was written, replied or edited (after the board's
 * own checks), so other modules can save what came with the form (attachments) or refuse it with a
 * {@code BusinessException}, which undoes the post too. Every listener order is named here, so the chain reads in one
 * place: the post's text is set from its document (the editor) at {@link #TEXT_ORDER}, the skin's fields are saved at
 * {@link #FIELDS_ORDER}, the files at {@link #FILES_ORDER}; a listener that reads one of them uses {@link #AFTER_TEXT},
 * {@link #AFTER_FIELDS} or {@link #AFTER_FILES}.
 *
 * @param created whether the post is new (written or replied) rather than edited
 */
public record ArticleSavedEvent(Board board, Long articleId, Long memberId, ArticleForm form, boolean created) {

    /** The order of the listener that sets a saved post's text; listeners reading the text use a later order. */
    public static final int TEXT_ORDER = 50;

    /** A listener that reads the saved text (e.g. a write template check). */
    public static final int AFTER_TEXT = TEXT_ORDER + 1;

    /** The order of the listener that saves the skin's fields ({@code SkinFields}). */
    public static final int FIELDS_ORDER = 100;

    /** A listener that reads the saved skin fields (e.g. a 구인 date, a QnA reward). */
    public static final int AFTER_FIELDS = FIELDS_ORDER + 1;

    /** The order of the listener that saves the files sent with the post ({@code AttachmentService}). */
    public static final int FILES_ORDER = 200;

    /** A listener that reads the saved files and editor images (whether the post has a picture). */
    public static final int AFTER_FILES = FILES_ORDER + 1;
}
