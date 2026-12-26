package com.javaboard.dto.collection;

import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchField;
import com.javaboard.dto.common.TextSearch;

import java.util.List;

/** The words of a title a member looks for among their own posts, to put one in their collection; empty for every post. */
public record CollectionPostSearch(String query) implements TextSearch {

    public CollectionPostSearch {
        query = TextSearch.normalize(query);
    }

    @Override
    public SearchField field() {
        return ArticleSearch.Field.TITLE;
    }

    @Override
    public List<? extends SearchField> fields() {
        return List.of(field());
    }
}
