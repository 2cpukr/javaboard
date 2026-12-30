package com.javaboard.dto.board;

import com.javaboard.dto.common.SearchField;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.common.TextSearch;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

/**
 * A board search: what to look in (title, content and comments by default) and the words (trimmed, at most 50
 * characters; each word must be found). An empty query means no search. The list may also be narrowed to
 * one category of the board ({@code category}, {@code null} for all), to posts with a picture ({@code photos}) and to
 * posts in one state of the board's skin ({@code state}, {@code null} for all) or not by a group of sellers
 * ("일반판매", {@code without}, {@code null} for all), with or without words. A viewer who may
 * see the list but not read the posts looks in the titles and authors only ({@code titlesOnly}): finding a post by a
 * word of its text would tell them the text.
 */
public record ArticleSearch(Field field, String query, Long category, boolean photos, PostState state, SellerGroup without, boolean titlesOnly)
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
        this(field, query, null, false, null, null, false);
    }

    /** This search for a viewer who may read the board's posts, or only see their titles in its list. */
    public ArticleSearch readable(boolean read) {
        return new ArticleSearch(field, query, category, photos, state, without, !read);
    }

    /** This search within a category of the board ({@code null}: all). */
    public ArticleSearch in(Long category) {
        return new ArticleSearch(field, query, category, photos, state, without, titlesOnly);
    }

    /** This search among the posts with a picture only, or among all. */
    public ArticleSearch photosOnly(boolean photos) {
        return new ArticleSearch(field, query, category, photos, state, without, titlesOnly);
    }

    /** This search among the posts in this state only ({@code null}: all). */
    public ArticleSearch inState(PostState state) {
        return new ArticleSearch(field, query, category, photos, state, without, titlesOnly);
    }

    /** This search without the posts of this group's members ("일반판매", {@code null}: all). */
    public ArticleSearch general(SellerGroup without) {
        return new ArticleSearch(field, query, category, photos, state, without, titlesOnly);
    }

    @Override
    public boolean general() {
        return without != null;
    }

    /** The check buttons that are on. */
    public ListChoice choice() {
        return new ListChoice(stateKey(), general());
    }

    @Override
    public String stateKey() {
        return state == null ? null : state.key();
    }

    /** Whether the list is narrowed to some of the posts without words or a category. */
    public boolean filtered() {
        return photos || state != null || without != null;
    }

    /**
     * Whether notices stand above the list: not among posts with a picture only. The check buttons leave them, since a
     * member's stay on and the member would never see a notice again.
     */
    public boolean withNotices() {
        return !photos;
    }

    /** The list this search was made in: the same category, photo filter and state without the words. */
    public ArticleSearch withoutWords() {
        return NONE.readable(!titlesOnly).in(category).photosOnly(photos).inState(state).general(without);
    }

    public ArticleSearch {
        field = field == null ? Field.ALL : field;
        field = titlesOnly && field != Field.AUTHOR ? Field.TITLE : field;
        query = TextSearch.normalize(query);
    }

    /**
     * The posts in the chosen category, with a picture, in the chosen state and not by the sellers left out, for either view of a post
     * ({@code Article}, {@code ArticleSummary}). Who may see them is each list's own condition.
     */
    public <T> Specification<T> narrowing() {
        Specification<T> found = Specification.unrestricted();
        if (category != null) {
            found = found.and((root, query, cb) -> cb.equal(root.get("categoryId"), category));
        }
        if (photos) {
            found = found.and((root, query, cb) -> cb.isTrue(root.get("photo")));
        }
        found = state == null ? found : found.and(state.where());
        return without == null ? found : found.and(without.others());
    }

    @Override
    public SearchWords words() {
        return SearchWords.ofPosts(query);
    }

    @Override
    public List<Field> fields() {
        return titlesOnly ? List.of(Field.TITLE, Field.AUTHOR) : List.of(Field.values());
    }
}
