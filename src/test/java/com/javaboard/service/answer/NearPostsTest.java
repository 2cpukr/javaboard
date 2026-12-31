package com.javaboard.service.answer;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiEmbedding;
import com.javaboard.service.board.ArticleQueryService;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A search whose meaning is not told in time goes on by its words alone. */
class NearPostsTest {

    @Test
    void withoutTheMeaningInTimeThereAreOnlyTheWords() {
        var vectors = mock(PostVectors.class);
        var boards = mock(AnswerBoards.class);
        var embedding = mock(AiEmbedding.class);
        var board = mock(Board.class);
        var search = mock(ArticleSearch.class);
        when(vectors.ready()).thenReturn(true);
        when(boards.ids()).thenReturn(Set.of(3L));
        when(embedding.configured()).thenReturn(true);
        when(embedding.ofSearch("하드 (전화번호)")).thenThrow(mock(AiChat.Unavailable.class));
        when(board.getId()).thenReturn(3L);
        when(search.query()).thenReturn("하드 010-1234-5678");

        assertThat(new NearPosts(vectors, boards, embedding, mock(ArticleSummaryRepository.class), mock(ArticleQueryService.class))
                .of(board, search, 1L)).isEmpty();
        verify(embedding).ofSearch("하드 (전화번호)");
        verify(vectors, never()).nearest(anyLong(), any(), any(), anyInt());
    }
}
