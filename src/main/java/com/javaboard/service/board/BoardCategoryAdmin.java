package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.CategoryMode;
import com.javaboard.dto.board.CategoryRequest;
import com.javaboard.dto.board.CategoryView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardCategoryRepository;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The categories of a board as its settings dialog saves them ({@link BoardAdminService}, in its transaction). */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class BoardCategoryAdmin {

    private final BoardCategoryRepository categories;
    private final ArticleRepository articles;
    private final BoardSkins skins;

    BoardCategoryAdmin(BoardCategoryRepository categories, ArticleRepository articles, BoardSkins skins) {
        this.articles = articles;
        this.categories = categories;
        this.skins = skins;
    }

    /** Each board's categories in their order, by board id. */
    Map<Long, List<CategoryView>> ofBoards(Collection<Long> boardIds) {
        return boardIds.isEmpty() ? Map.of() : categories.findOfBoards(boardIds).stream().collect(Collectors.groupingBy(
                BoardCategory::getBoardId, Collectors.mapping(CategoryView::of, Collectors.toList())));
    }

    /**
     * Sets how the saved board uses categories and which it has, in this order: one with an id keeps its posts under
     * the new name, a missing one is deleted (its posts stay, without a category). {@code null} leaves them as they are.
     */
    void save(Board board, CategoryMode mode, List<CategoryRequest> wanted) {
        if (mode != CategoryMode.OFF && !skins.of(board.getSkin()).usesPostForm()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "categoryMode", "이 스킨의 게시판에서는 카테고리를 쓸 수 없습니다.");
        }
        board.changeCategoryMode(mode);
        var current = categories.findOfBoard(board.getId());
        if (wanted == null ? current.isEmpty() : wanted.isEmpty()) {
            if (mode != CategoryMode.OFF) {
                throw refused("카테고리를 하나 이상 추가하세요.");
            }
        }
        if (wanted == null) {
            return;
        }
        var names = new HashSet<String>();
        for (var category : wanted) {
            if (!names.add(category.name().toLowerCase(Locale.ROOT))) {
                throw refused("같은 이름의 카테고리가 있습니다: " + category.name());
            }
        }
        var left = current.stream().collect(Collectors.toMap(BoardCategory::getId, Function.identity()));
        for (int i = 0; i < wanted.size(); i++) {
            var category = wanted.get(i);
            var kept = category.id() == null ? null : left.remove(category.id());
            if (kept != null) {
                kept.change(category.name(), i);
            } else {
                categories.save(new BoardCategory(board.getId(), category.name(), i));
            }
        }
        if (!left.isEmpty()) {
            // The foreign key would clear them too, but looking in every board's partition for each category.
            articles.clearCategories(board.getId(), left.keySet());
            categories.deleteAll(left.values());
        }
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "categories", message);
    }
}
