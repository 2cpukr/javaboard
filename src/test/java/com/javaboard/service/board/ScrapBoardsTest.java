package com.javaboard.service.board;

import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.BoardEntry;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The profile card's 스크랩 stands only while a board in the member's own menu allows scraps. */
class ScrapBoardsTest {

    private final BoardDirectory directory = mock(BoardDirectory.class);
    private final ScrapBoards scrapBoards = new ScrapBoards(directory);

    private static BoardEntry board(long id, boolean scraps) {
        return new BoardEntry(id, "b" + id, "게시판", ListScope.ALL, true, 1L, "그룹", true, false, false, "basic", false, false, scraps, false);
    }

    private static List<BoardMenu> menu(long... boards) {
        return List.of(new BoardMenu(1L, "그룹",
                Arrays.stream(boards).mapToObj(id -> new BoardMenu.Item(id, "b" + id, "게시판", true)).toList()));
    }

    @Test
    void onlyABoardInTheMenuThatAllowsScrapsCounts() {
        when(directory.all()).thenReturn(List.of(board(1, false), board(2, true)));
        assertThat(scrapBoards.anyIn(menu(1, 2))).isTrue();
        assertThat(scrapBoards.anyIn(menu(1))).as("a board the member does not see").isFalse();
        assertThat(scrapBoards.anyIn(List.of())).isFalse();
        assertThat(scrapBoards.anyIn(null)).isFalse();
    }
}
