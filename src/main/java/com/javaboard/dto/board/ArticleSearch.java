package com.javaboard.dto.board;

import com.javaboard.dto.common.SearchField;
import com.javaboard.dto.common.TextSearch;

import java.util.List;

/**
 * A board search: what to look in (title, content and comments by default) and the words (trimmed, at most 50
 * characters; each word must be found). An empty query means no search. The list may also be narrowed to
 * one category of the board ({@code category}, {@code null} for all), to posts with a picture ({@code photos}) and to
 * posts in one state of the board's skin ({@code state}, {@code null} for all), with or without words.
 */
public record ArticleSearch(Field field, String query, Long category, boolean photos, PostState state)
        implements TextSearch {

    public enum Field implements SearchField {
        ALL("제목+내용+댓글"), TITLE_CONTENT("제목+내용"), TITLE("제목"), CONTENT("내용"), COMMENT("댓글"), AUTHOR("글쓴이");

        private final String label;

        Field(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public static final ArticleSearch NONE = new ArticleSearch(Field.ALL, "");

    public ArticleSearch(Field field, String query) {
        this(field, query, null, false, null);
    }

    /** This search within a category of the board ({@code null}: all). */
    public ArticleSearch in(Long category) {
        return new ArticleSearch(field, query, category, photos, state);
    }

    /** This search among the posts with a picture only, or among all. */
    public ArticleSearch photosOnly(boolean photos) {
        return new ArticleSearch(field, query, category, photos, state);
    }

    /** This search among the posts in this state only ({@code null}: all). */
    public ArticleSearch inState(PostState state) {
        return new ArticleSearch(field, query, category, photos, state);
    }

    @Override
    public String stateKey() {
        return state == null ? null : state.key();
    }

    /** Whether the list is narrowed to some of the posts without words or a category: no notices stand above it. */
    public boolean filtered() {
        return photos || state != null;
    }

    /** The list this search was made in: the same category, photo filter and state without the words. */
    public ArticleSearch withoutWords() {
        return NONE.in(category).photosOnly(photos).inState(state);
    }

    public ArticleSearch {
        field = field == null ? Field.ALL : field;
        query = TextSearch.normalize(query);
    }

    @Override
    public List<Field> fields() {
        return List.of(Field.values());
    }
}
