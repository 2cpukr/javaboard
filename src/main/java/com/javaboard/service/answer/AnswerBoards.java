package com.javaboard.service.answer;

import com.javaboard.domain.answer.AnswerBoard;
import com.javaboard.domain.answer.ListAnswers;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.ListScope;
import com.javaboard.repository.answer.AnswerBoardRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.common.EntityChanges;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.common.KeptValue;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The boards that offer "AI 답 보기" and to whom, kept a minute: every searched list asks. */
@Component
public class AnswerBoards {

    private final AnswerBoardRepository boards;
    private final BoardDirectory directory;
    private final AuditRecorder audit;
    private final KeptValue<Map<Long, ListAnswers>> kept = new KeptValue<>(Duration.ofMinutes(1));

    AnswerBoards(AnswerBoardRepository boards, BoardDirectory directory, AuditRecorder audit, EntityChanges changes) {
        this.boards = boards;
        this.directory = directory;
        this.audit = audit;
        changes.onChange(List.of(AnswerBoard.class), kept::clear);
    }

    ListAnswers of(Long boardId) {
        return chosen().getOrDefault(boardId, ListAnswers.OFF);
    }

    /** The boards whose posts are sent out: chosen, and not made a board of questions (1:1 문의) since. */
    Set<Long> ids() {
        return chosen().keySet().stream().filter(id -> directory.byId(id).filter(AnswerBoards::forAnAi).isPresent())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Questions only their writer and the managers see are nothing to read to an AI. */
    static boolean forAnAi(BoardEntry board) {
        return board.listScope() == ListScope.ALL;
    }

    private Map<Long, ListAnswers> chosen() {
        return kept.get(() -> boards.findAll().stream().collect(Collectors.toMap(AnswerBoard::getBoardId, AnswerBoard::getAudience)));
    }

    /** Saves what changed; each change is audited with its board. */
    @Transactional(propagation = Propagation.MANDATORY)
    void choose(Map<Long, ListAnswers> wanted) {
        var now = boards.findAll().stream().collect(Collectors.toMap(AnswerBoard::getBoardId, Function.identity()));
        wanted.forEach((boardId, audience) -> {
            var board = now.get(boardId);
            if (audience == (board == null ? ListAnswers.OFF : board.getAudience())) {
                return;
            }
            if (board == null) {
                boards.save(new AnswerBoard(boardId, audience));
            } else if (audience == ListAnswers.OFF) {
                boards.delete(board);
            } else {
                board.offerTo(audience);
            }
            audit.recordAdminAction(AuditAction.AI_ANSWER_BOARD_UPDATE, String.valueOf(boardId), "audience=" + audience);
        });
    }
}
