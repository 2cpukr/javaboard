package com.javaboard.service.collection;

import com.javaboard.domain.collection.CollectionKey;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Putting a post into a collection, a member's or the site's: on top, once, and at most {@value CollectionItems#MAX}. */
class CollectionOrderTest {

    private static final long ID = 7L;
    private static final long POST = 40L;

    private final PostCollectionItemRepository items = mock(PostCollectionItemRepository.class);
    private final CollectionOrder order = new CollectionOrder(mock(CollectionPosts.class), items);
    private final PostCollection collection = new PostCollection(1L, CollectionKey.generate());

    @BeforeEach
    void saved() {
        ReflectionTestUtils.setField(collection, "id", ID);
    }

    private void holds(long posts, Integer firstPlace) {
        when(items.countByCollectionId(ID)).thenReturn(posts);
        when(items.findFirstPlace(ID)).thenReturn(Optional.ofNullable(firstPlace));
    }

    private int placeOfTheNewOne() {
        assertThat(order.putFirst(collection, POST, 3L, null)).isTrue();
        var saved = ArgumentCaptor.forClass(PostCollectionItem.class);
        verify(items).save(saved.capture());
        assertThat(saved.getValue().getArticleId()).isEqualTo(POST);
        return saved.getValue().getSortOrder();
    }

    @Test
    void theFirstOneStartsTheOrder() {
        holds(0, null);
        assertThat(placeOfTheNewOne()).isZero();
    }

    @Test
    void aNewOneGoesAboveTheOthersUpToTheLast() {
        holds(CollectionItems.MAX - 1, -4);
        assertThat(placeOfTheNewOne()).isEqualTo(-5);
    }

    @Test
    void aFullCollectionRefusesAnotherOne() {
        holds(CollectionItems.MAX, 0);
        assertThatThrownBy(() -> order.putFirst(collection, POST, 3L, null)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("100개까지")
                .satisfies(refused -> assertThat(((BusinessException) refused).getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verify(items, never()).save(any());
    }

    @Test
    void oneAlreadyInStaysWhereItIsEvenWhenFull() {
        holds(CollectionItems.MAX, 0);
        when(items.existsByCollectionIdAndArticleId(ID, POST)).thenReturn(true);
        assertThat(order.putFirst(collection, POST, 3L, null)).isFalse();
        verify(items, never()).save(any());
    }
}
