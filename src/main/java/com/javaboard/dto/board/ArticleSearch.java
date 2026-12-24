package com.javaboard.dto.board;

import com.javaboard.dto.common.SearchField;
import com.javaboard.dto.common.TextSearch;

import java.util.List;

/**
 * A board search: what to look in (title, content and comments by default) and the words (trimmed, at most 50
 * characters; each word must be found). An empty query means no search. The list may also be narrowed to
 * one category of the board ({@code category}, {@code null} for all) and to posts with a picture ({@code photos}),
 * with or without words.
 */
public record ArticleSearch(Field field, String query, Long category, boolean photos) implements TextSearch {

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
        this(field, query, null, false);
    }

    /** This search within a category of the board ({@code null}: all). */
    public ArticleSearch in(Long category) {
        return new ArticleSearch(field, query, category, photos);
    }

    /** This search among the posts with a picture only, or among all. */
    public ArticleSearch photosOnly(boolean photos) {
        return new ArticleSearch(field, query, category, photos);
    }

    /** The list this search was made in: the same category and photo filter without the words. */
    public ArticleSearch withoutWords() {
        return NONE.in(category).photosOnly(photos);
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
