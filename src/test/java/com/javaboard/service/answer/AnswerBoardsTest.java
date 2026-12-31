package com.javaboard.service.answer;

import com.javaboard.domain.answer.AnswerBoard;
import com.javaboard.domain.answer.ListAnswers;
import com.javaboard.domain.board.ListScope;
import com.javaboard.repository.answer.AnswerBoardRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.common.EntityChanges;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardDirectory;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Whose posts are sent out to be made into vectors: of chosen boards, but not of one that became a board of questions. */
class AnswerBoardsTest {

    private final AnswerBoardRepository chosen = mock(AnswerBoardRepository.class);
    private final BoardDirectory directory = mock(BoardDirectory.class);
    private final AnswerBoards boards = new AnswerBoards(chosen, directory, mock(AuditRecorder.class), mock(EntityChanges.class));

    private void board(long id, ListScope scope, boolean open) {
        var entry = mock(BoardEntry.class);
        when(entry.listScope()).thenReturn(scope);
        when(entry.open()).thenReturn(open);
        when(directory.byId(id)).thenReturn(Optional.of(entry));
    }

    @Test
    void aBoardOfQuestionsIsLeftOutAndComesBackWithItsPosts() {
        when(chosen.findAll()).thenReturn(List.of(new AnswerBoard(1L, ListAnswers.MEMBERS), new AnswerBoard(2L, ListAnswers.MEMBERS),
                new AnswerBoard(3L, ListAnswers.ADMINS), new AnswerBoard(4L, ListAnswers.MEMBERS)));
        board(1, ListScope.ALL, true);
        board(2, ListScope.OWN, true);
        board(3, ListScope.ALL, false);
        assertThat(boards.ids()).as("closed for a while keeps its vectors, gone does not").containsExactlyInAnyOrder(1L, 3L);
        assertThat(boards.of(2L)).as("still chosen, to be turned off or on again").isEqualTo(ListAnswers.MEMBERS);
        board(2, ListScope.ALL, true);
        assertThat(boards.ids()).containsExactlyInAnyOrder(1L, 2L, 3L);
    }
}
