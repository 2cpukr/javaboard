package com.javaboard.service.answer;

import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiEmbedding;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** When posts are sent for their numbers: only with everything in place, a part at a time, and never what cannot be kept. */
class PostVectorMakerTest {

    private static final PostVectors.Waiting POST = new PostVectors.Waiting(7, "팝니다 010-1234-5678", "계좌 110-123-456789",
            LocalDateTime.of(2026, 12, 30, 10, 0));

    private final PostVectors vectors = mock(PostVectors.class);
    private final AnswerBoards boards = mock(AnswerBoards.class);
    private final AiEmbedding embedding = mock(AiEmbedding.class);
    private final PostVectorMaker maker = new PostVectorMaker(vectors, boards, embedding);

    @BeforeEach
    void everythingInPlace() {
        when(vectors.ready()).thenReturn(true);
        when(boards.ids()).thenReturn(Set.of(3L));
        when(embedding.configured()).thenReturn(true);
        when(embedding.model()).thenReturn("small");
        when(embedding.of(any())).thenReturn(List.of(new float[]{1}));
        when(vectors.waiting(eq(3L), eq("small"), anyInt(), anyInt())).thenReturn(List.of(POST));
    }

    @Test
    void sendsNoPersonalDataAndOnlyAPartAtATime() {
        maker.run();
        verify(embedding, times(PostVectorMaker.CALLS)).of(List.of("팝니다 (전화번호)\n계좌 (계좌번호)"));
        assertThat(maker.problem()).isNull();
    }

    @Test
    void sendsNothingWithoutPgvectorKeyOrBoard() {
        when(vectors.ready()).thenReturn(false);
        maker.run();
        verify(vectors, never()).forgetOthers(any());
        when(vectors.ready()).thenReturn(true);
        when(embedding.configured()).thenReturn(false);
        maker.run();
        when(embedding.configured()).thenReturn(true);
        when(boards.ids()).thenReturn(Set.of());
        maker.run();
        verify(vectors).forgetOthers(Set.of());
        verify(embedding, never()).of(any());
    }

    @Test
    void stopsAtTheFirstRefusalSaysSoAndGoesOnNextTime() {
        when(embedding.of(any())).thenThrow(mock(AiChat.Refused.class)).thenReturn(List.of(new float[]{1}));
        maker.run();
        verify(embedding, times(1)).of(any());
        verify(vectors, never()).keep(anyLong(), any(), any(), any());
        assertThat(maker.problem()).contains("거부");
        maker.run();
        verify(vectors, times(PostVectorMaker.CALLS)).keep(anyLong(), any(), any(), any());
        assertThat(maker.problem()).isNull();
    }
}
