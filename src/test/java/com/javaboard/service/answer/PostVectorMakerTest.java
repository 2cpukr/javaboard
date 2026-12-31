package com.javaboard.service.answer;

import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiEmbedding;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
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
        when(vectors.waiting(eq(3L), eq("small"), anyInt(), anyInt())).thenReturn(List.of(POST), List.of());
    }

    private static PostVectors.Waiting post(long id, int letters) {
        return new PostVectors.Waiting(id, "글" + id, "가".repeat(letters), POST.updatedAt());
    }

    /** The posts still without numbers, as the table would tell: those kept are not asked for again. */
    private List<PostVectors.Waiting> waiting(PostVectors.Waiting... posts) {
        var left = new ArrayList<>(List.of(posts));
        when(vectors.waiting(eq(3L), eq("small"), anyInt(), anyInt())).thenAnswer(call -> List.copyOf(left));
        doAnswer(call -> left.removeAll(call.<List<PostVectors.Waiting>>getArgument(2))).when(vectors).keep(anyLong(), any(), any(), any());
        return left;
    }

    private List<Integer> sizesSent() {
        var sent = ArgumentCaptor.<List<String>>captor();
        verify(embedding, atLeastOnce()).of(sent.capture());
        return sent.getAllValues().stream().map(List::size).toList();
    }

    /** A computer without a graphics card answers two long posts in time, but not fifty. */
    @Test
    void longPostsGoAFewAtATimeAndShortOnesTogether() {
        var left = waiting(post(9, 3000), post(8, 2000), post(7, 2000), post(6, 2000), post(5, 1000), post(4, 10), post(3, 10));
        maker.run();
        assertThat(left).isEmpty();
        assertThat(sizesSent()).containsExactly(2, 2, 3);
        assertThat(maker.problem()).isNull();
    }

    @Test
    @Timeout(20)
    void aRunEndsInTimeHoweverManyPostsAreWaiting() {
        when(vectors.waiting(eq(3L), eq("small"), anyInt(), anyInt())).thenReturn(List.of(POST));
        new PostVectorMaker(vectors, boards, embedding, Duration.ofMillis(300)).run();
        verify(embedding, atLeast(2)).of(any());
    }

    @Test
    void whatWasMadeStaysWhenALaterPartFailsAndTheRunStopsThere() {
        var left = waiting(post(9, 2000), post(8, 2000), post(7, 2000), post(6, 2000));
        when(embedding.of(any())).thenReturn(List.of(new float[]{1})).thenThrow(mock(AiChat.Unavailable.class));
        maker.run();
        assertThat(left).extracting(PostVectors.Waiting::id).containsExactly(7L, 6L);
        verify(embedding, times(2)).of(any());
        assertThat(maker.problem()).contains("답하지 않았습니다");
    }

    @Test
    void sendsNoPersonalData() {
        maker.run();
        verify(embedding, times(1)).of(List.of("팝니다 (전화번호)\n계좌 (계좌번호)"));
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
        waiting(POST);
        when(embedding.of(any())).thenThrow(mock(AiChat.Refused.class)).thenReturn(List.of(new float[]{1}));
        maker.run();
        verify(embedding, times(1)).of(any());
        verify(vectors, never()).keep(anyLong(), any(), any(), any());
        assertThat(maker.problem()).contains("거부");
        maker.run();
        verify(vectors, times(1)).keep(anyLong(), any(), any(), any());
        assertThat(maker.problem()).isNull();
    }
}
