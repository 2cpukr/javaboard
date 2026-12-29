package com.javaboard.service.board.skin;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.common.CoreAddress;
import com.javaboard.dto.common.HiddenCharacters;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.web.ProductLinks;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * A line written in the list of a 한줄 board ({@link OneLineBoardSkin}): the one line is the post's title and its
 * text. The web list and the app check a line here, so both refuse the same things.
 */
@Component
public class OneLinePosts {

    private final BoardSkins skins;
    private final Validator validator;
    private final ProductLinks products;

    public OneLinePosts(BoardSkins skins, Validator validator, ProductLinks products) {
        this.products = products;
        this.skins = skins;
        this.validator = validator;
    }

    /** {@code board} when its skin writes in its list; any other board has no such address (404). */
    public Board lineBoard(Board board) {
        if (skins.of(board.getSkin()).postPages()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        return board;
    }

    /**
     * The post form of a line: the line's own rules first (filled in, short), then the post title's (no control
     * characters, banned words). A refusal is 409 with the reason to show.
     */
    public ArticleForm form(String text) {
        var line = text == null ? "" : text.strip();
        line = CoreAddress.in(line);
        var form = new ArticleForm(line, line, false);
        if (HiddenCharacters.showsNothing(line)) {
            throw new BusinessException(HttpStatus.CONFLICT, "내용을 입력하세요.");
        }
        if (line.length() > OneLineBoardSkin.MAX_LENGTH) {
            throw new BusinessException(HttpStatus.CONFLICT, OneLineBoardSkin.MAX_LENGTH + "자 이하로 입력하세요.");
        }
        validator.validateProperty(form, "title").stream().findFirst().ifPresent(violation -> {
            throw new BusinessException(HttpStatus.CONFLICT, violation.getMessage());
        });
        products.replaceIn(form);
        return form;
    }
}
