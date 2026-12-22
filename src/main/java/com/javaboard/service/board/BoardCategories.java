package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.dto.board.CategoryField;
import com.javaboard.dto.board.CategoryView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardCategoryRepository;
import com.javaboard.service.board.skin.BoardSkins;
import jakarta.persistence.EntityManager;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The categories of a board's posts (게시판 카테고리), for boards that turn them on ({@link CategoryMode}) and write
 * through the post form: the choices of the list and the form, and the category saved with a post
 * ({@link ArticleSavedEvent}). A thread has one category: its first post's author picks it, replies take it over and
 * follow a change. Administrators edit them in {@link BoardCategoryAdmin}.
 */
@Service
public class BoardCategories {

    private static final String FORM_FIELD = "extras[" + CategoryField.NAME + "]";

    private final BoardCategoryRepository categories;
    private final ArticleRepository articles;
    private final BoardSkins skins;
    private final EntityManager entityManager;

    public BoardCategories(BoardCategoryRepository categories, ArticleRepository articles, BoardSkins skins,
                           EntityManager entityManager) {
        this.categories = categories;
        this.articles = articles;
        this.skins = skins;
        this.entityManager = entityManager;
    }

    /** The board's categories in their order; none (and nothing read) on a board that does not use them. */
    @Transactional(readOnly = true)
    public List<CategoryView> of(Board board) {
        return uses(board) ? categories.findOfBoard(board.getId()).stream().map(CategoryView::of).toList() : List.of();
    }

    /** The field a first post's form offers; empty on a board without categories. */
    @Transactional(readOnly = true)
    public Optional<CategoryField> field(Board board) {
        var names = of(board).stream().map(CategoryView::name).toList();
        return names.isEmpty() ? Optional.empty()
                : Optional.of(new CategoryField(board.getCategoryMode() == CategoryMode.REQUIRED, names));
    }

    /** The name of the post's category; empty when it has none or its board does not use them now. */
    @Transactional(readOnly = true)
    public Optional<String> nameOf(Board board, ArticleHead article) {
        return article.getCategoryId() == null || !uses(board) ? Optional.empty()
                : categories.findById(article.getCategoryId()).map(BoardCategory::getName);
    }

    private boolean uses(Board board) {
        return board.getCategoryMode() != CategoryMode.OFF && skins.of(board.getSkin()).usesPostForm();
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onSaved(ArticleSavedEvent event) {
        var board = event.board();
        if (!uses(board)) {
            return;
        }
        var article = entityManager.find(Article.class, event.articleId());
        if (!article.isFirstPost()) {
            if (event.created()) {
                article.useCategory(articles.findThreadCategory(board.getId(), article.getThreadNo()).orElse(null));
            }
            return;
        }
        var typed = event.form().getExtras().get(CategoryField.NAME);
        if (typed == null && !event.created()) {
            return; // an app that does not know the field leaves the category as it is
        }
        var picked = picked(board, article, typed == null ? "" : typed.strip());
        if (!event.created() && !Objects.equals(picked, article.getCategoryId())) {
            articles.changeRepliesCategory(board.getId(), article.getThreadNo(), picked);
        }
        article.useCategory(picked);
    }

    /** The id of the category with this name; 409 next to the field for an unknown one or none where one is needed. */
    private Long picked(Board board, Article article, String name) {
        var choices = of(board);
        if (name.isEmpty()) {
            if (board.getCategoryMode() == CategoryMode.REQUIRED && !article.isNotice() && !choices.isEmpty()) {
                throw refused("카테고리를 고르세요.");
            }
            return null;
        }
        return choices.stream().filter(choice -> choice.name().equals(name)).map(CategoryView::id).findFirst()
                .orElseThrow(() -> refused("카테고리는 목록에서 고르세요."));
    }

    /** A copied or moved post keeps its category where the target board has one of the same name. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onCopied(ArticleCopiedEvent event) {
        var source = entityManager.find(Article.class, event.sourceId());
        if (source.getCategoryId() == null) {
            return;
        }
        categories.findById(source.getCategoryId()).flatMap(category -> categories.findOfBoard(event.target().getId())
                        .stream().filter(other -> other.getName().equals(category.getName())).findFirst())
                .ifPresent(same -> entityManager.find(Article.class, event.copyId()).useCategory(same.getId()));
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.CONFLICT, FORM_FIELD, message);
    }
}
