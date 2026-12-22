package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.dto.board.CategoryField;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Every {@link BoardSkin} bean (list skins, {@code boards.skin}); each skin's fields use distinct names and columns,
 * and its options distinct names.
 */
@Component
public class BoardSkins extends SkinRegistry<BoardSkin> {

    public BoardSkins(List<BoardSkin> skins) {
        super(skins, BoardSettings.DEFAULT_SKIN, "skin", "스킨을 다시 고르세요.");
        skins.forEach(BoardSkins::requireDistinctFields);
    }

    /**
     * The board, when its skin writes posts through the post form; a 한줄 board writes in its list and a 상담 문의
     * board in its own form (404).
     */
    public Board requirePostForm(Board board) {
        if (!of(board.getSkin()).usesPostForm()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        return board;
    }

    /** The board, when its skin writes posts through its own form {@code form} ({@link BoardSkin#writeForm}); otherwise 404. */
    public Board requireWriteForm(Board board, String form) {
        if (!form.equals(of(board.getSkin()).writeForm())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        return board;
    }

    /** The skins that keep settings per board (their boards get the 스킨 설정 button). */
    public java.util.Set<String> withOptions() {
        return all().stream().filter(skin -> !skin.options().isEmpty()).map(BoardSkin::id)
                .collect(java.util.stream.Collectors.toSet());
    }

    /** A skin's fields need their own names and columns; a mistake stops startup instead of mixing values. */
    private static void requireDistinctFields(BoardSkin skin) {
        var fields = skin.fields();
        if (fields.stream().map(SkinField::name).distinct().count() != fields.size()
                || fields.stream().map(SkinField::column).distinct().count() != fields.size()) {
            throw new IllegalStateException("Skin " + skin.id() + " uses a field name or spare column twice");
        }
        if (fields.stream().anyMatch(field -> field.name().equals(CategoryField.NAME))) {
            throw new IllegalStateException("Skin " + skin.id() + " uses the field name of the board's categories");
        }
        var options = skin.options();
        if (options.stream().map(SkinOption::name).distinct().count() != options.size()) {
            throw new IllegalStateException("Skin " + skin.id() + " uses an option name twice");
        }
    }
}
