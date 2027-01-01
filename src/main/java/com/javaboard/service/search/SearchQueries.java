package com.javaboard.service.search;

import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.search.SiteSearch;
import com.javaboard.service.searchlimit.BigramSearch;
import com.javaboard.service.wordfilter.WordFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/**
 * The searches people type on a board list and the site search: a query with a word of the search banned-word list
 * ({@link WordFilter#findInSearch}) or without one word of at least {@link BigramSearch#minWordLength} letters (three, two
 * with pg_bigm; not for an author search, which looks up a nickname) is not searched (nor recorded in the statistics)
 * and comes back with the refusal to show; any other query is searched, then recorded with the number of results
 * ({@link BoardSearchLogs}). The web and the app API both search through here.
 */
@Service
public class SearchQueries {

    public static final String REFUSED = "검색할 수 없는 단어가 들어 있습니다: ";
    /** After the fewest letters one of the words needs. */
    public static final String TOO_SHORT = "글자 이상인 낱말을 하나는 넣어 주세요.";

    /** The search to run (no search when refused) and the refusal to show ({@code null}: none). */
    public record Checked<S>(S search, String refusal) {
    }

    private final WordFilter wordFilter;
    private final BoardSearchLogs logs;
    private final BigramSearch bigram;

    public SearchQueries(WordFilter wordFilter, BoardSearchLogs logs, BigramSearch bigram) {
        this.wordFilter = wordFilter;
        this.logs = logs;
        this.bigram = bigram;
    }

    public Checked<ArticleSearch> board(ArticleSearch.Field field, String query) {
        var refusal = field == ArticleSearch.Field.AUTHOR ? bannedWord(query) : refusal(query);
        return new Checked<>(new ArticleSearch(field, refusal == null ? query : null), refusal);
    }

    public Checked<SiteSearch> site(String query, Long board, SiteSearch.Sort sort) {
        var refusal = refusal(query);
        return new Checked<>(new SiteSearch(refusal == null ? query : null, board, sort), refusal);
    }

    /** The words of a list with a search of its own that looks at texts, by the same rules; not recorded in the statistics. */
    public Checked<String> words(String query) {
        var refusal = refusal(query);
        return new Checked<>(refusal == null ? query : null, refusal);
    }

    /** Records a board list search that was run, with the number of posts it found. */
    public void recordBoard(Long boardId, ArticleSearch search, int page, long results, HttpServletRequest request,
                            Authentication authentication) {
        logs.record(boardId, search, page, results, request, authentication);
    }

    /** Records a site search that was run, with the number of posts it found. */
    public void recordSite(SiteSearch search, int page, long results, HttpServletRequest request,
                           Authentication authentication) {
        logs.recordSite(search, page, results, request, authentication);
    }

    private String refusal(String query) {
        var banned = bannedWord(query);
        return banned != null ? banned : tooShort(query);
    }

    private String bannedWord(String query) {
        return wordFilter.findInSearch(query).map(word -> REFUSED + word).orElse(null);
    }

    private String tooShort(String query) {
        var words = SearchWords.ofPosts(query);
        int min = bigram.minWordLength();
        return !words.isEmpty() && words.from(min).isEmpty() ? min + TOO_SHORT : null;
    }
}
