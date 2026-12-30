package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardListChoice;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.repository.board.BoardListChoiceRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The check buttons over a board's list ("일반판매", "판매중만") as each member left them (user decision 2026-12-30:
 * kept with the member, so the same on every device). Only what is on is kept, and nothing is asked on a board without
 * such buttons.
 */
@Service
public class ListChoices {

    private final BoardListChoiceRepository choices;
    private final BoardSkins skins;
    private final UpdateOrInsert updateOrInsert;
    private final NewTransaction transaction;

    public ListChoices(BoardListChoiceRepository choices, BoardSkins skins, UpdateOrInsert updateOrInsert,
                       NewTransaction transaction) {
        this.choices = choices;
        this.skins = skins;
        this.updateOrInsert = updateOrInsert;
        this.transaction = transaction;
    }

    /** What the member left on over this board's list; {@link ListChoice#NONE} for a visitor. */
    @Transactional(readOnly = true)
    public ListChoice of(Board board, Long userId) {
        if (userId == null || !offered(board)) {
            return ListChoice.NONE;
        }
        return choices.findByUserIdAndBoardId(userId, board.getId())
                .map(kept -> offered(board, new ListChoice(kept.getState(), kept.isGeneral()))).orElse(ListChoice.NONE);
    }

    /** Keeps these check buttons for the member; what the board does not offer is left out. */
    public void keep(Board board, Long userId, ListChoice wanted) {
        var choice = offered(board, wanted);
        if (choice.equals(ListChoice.NONE)) {
            transaction.run(() -> choices.deleteMine(userId, board.getId()));
        } else {
            updateOrInsert.apply(() -> choices.change(userId, board.getId(), choice.state(), choice.general()),
                    () -> new BoardListChoice(userId, board.getId(), choice.state(), choice.general()));
        }
    }

    private boolean offered(Board board) {
        var skin = skins.of(board.getSkin());
        return !skin.states().isEmpty() || skin.sellerGroup(board) != null;
    }

    private ListChoice offered(Board board, ListChoice choice) {
        var skin = skins.of(board.getSkin());
        return new ListChoice(skin.state(choice.state()).isPresent() ? choice.state() : null,
                choice.general() && skin.sellerGroup(board) != null);
    }
}
