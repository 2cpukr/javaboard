package com.javaboard.service.answer;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.PostOpening;
import com.javaboard.service.ai.SentText;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.post.PostLister;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The posts an AI may read for this member: those the searched list shows and those near it in meaning
 * ({@link NearPosts}), and only what the member would see by opening them as things are ({@link ArticleReading#shown}:
 * not a blocked member's, not one that costs points), never a secret post, not those of members who keep their writing
 * away from AI (마이페이지 "내 글을 AI에게 보이지 않기"), not even for themselves, nor those searches never find (금지어).
 */
@Component
class FoundPosts {

    static final int MAX = 15;
    static final int MAX_TEXT = 1000;
    /** Evens out the two lists: a post early in either comes early, one in both before one in either. */
    private static final double RANK_OFFSET = 60;

    /**
     * A post the AI reads.
     *
     * @param byWords  the searched list shows it
     * @param nearness how near it is in meaning; {@code null} when not found so
     */
    record Post(ArticleRow row, boolean byWords, Double nearness) {
    }

    /** The posts read, the likeliest first, and what an AI is sent of them. */
    record Read(List<Post> posts, String question) {
    }

    private final ArticleReading reading;
    private final ArticleRepository articles;
    private final McpHiddenMembers hidden;
    private final NearPosts nearPosts;
    private final BoardSkins skins;
    private final WordFilter wordFilter;
    private final DisplayTime time;

    FoundPosts(ArticleReading reading, ArticleRepository articles, McpHiddenMembers hidden, NearPosts nearPosts, BoardSkins skins,
               WordFilter wordFilter, DisplayTime time) {
        this.time = time;
        this.reading = reading;
        this.articles = articles;
        this.hidden = hidden;
        this.nearPosts = nearPosts;
        this.skins = skins;
        this.wordFilter = wordFilter;
    }

    /** Whether there may be posts to read though the list shows none. */
    boolean beyondWords(Board board) {
        return nearPosts.ready(board);
    }

    /** Waits for the AI that says what the search means: call it outside a transaction. */
    Read read(Board board, BoardPermissions permissions, PostLister.Listed listed, Long memberId) {
        var words = listed.list().rows();
        var near = nearPosts.of(board, listed.list().search(), memberId);
        var nearness = near.map(NearPosts.Near::nearness).orElse(Map.of());
        var badges = new HashMap<>(listed.badges());
        near.ifPresent(found -> badges.putAll(skins.of(board.getSkin()).rowBadges(board, found.list())));

        var points = new HashMap<Long, Double>();
        var rows = new HashMap<Long, ArticleRow>();
        for (var list : List.of(words, near.map(found -> found.list().rows()).orElse(List.of()))) {
            for (int i = 0; i < list.size(); i++) {
                points.merge(list.get(i).id(), 1 / (RANK_OFFSET + i), Double::sum);
                rows.put(list.get(i).id(), list.get(i));
            }
        }
        var byWords = words.stream().map(ArticleRow::id).collect(Collectors.toSet());
        var shown = reading.shown(board, rows.keySet(), memberId, permissions);
        var found = rows.values().stream().filter(row -> !row.secret() && shown.contains(row.id()))
                .filter(row -> !hidden.hiddenKey(row.authorKey()))
                .sorted(Comparator.comparing((ArticleRow row) -> points.get(row.id())).thenComparing(ArticleRow::id).reversed())
                .limit(MAX).map(row -> new Post(row, byWords.contains(row.id()), nearness.get(row.id()))).toList();
        return question(board, listed.list().search().query(), found, badges);
    }

    /** With whole dates, the year too, and today's: how old a post is matters. No names and no personal data ({@link SentText}): the AI is told what was written, not by whom. */
    private Read question(Board board, String query, List<Post> found, Map<Long, RowBadge> badges) {
        if (found.isEmpty()) {
            return new Read(List.of(), "");
        }
        var texts = articles.openings(board.getId(), found.stream().map(post -> post.row().id()).toList(), MAX_TEXT + SentText.MARGIN).stream()
                .collect(Collectors.toMap(PostOpening::id, Function.identity()));
        var unwanted = Set.copyOf(wordFilter.words(WordFilterList.SEARCH_HIDDEN));
        var read = new ArrayList<Post>();
        var question = new StringBuilder("검색한 말: ").append(query).append("\n게시판: ").append(board.getName())
                .append("\n오늘: ").append(time.today());
        for (var post : found) {
            var row = post.row();
            var opening = texts.get(row.id());
            if (opening == null) {
                continue; // Deleted since it was found.
            }
            var text = opening.text() == null ? "" : opening.text();
            var written = (row.title() + "\n" + text).toLowerCase(Locale.ROOT);
            if (unwanted.stream().anyMatch(word -> written.contains(word.toLowerCase(Locale.ROOT)))) {
                continue;
            }
            read.add(post);
            question.append("\n\n[").append(read.size()).append("] ").append(row.title()).append("\n쓴 날: ")
                    .append(time.formatDate(opening.createdAt()));
            var badge = badges.get(row.id());
            if (badge != null) {
                question.append("\n상태: ").append(badge.text());
            }
            question.append('\n').append(SentText.opening(text, MAX_TEXT)).append(text.length() > MAX_TEXT ? "(뒤 줄임)" : "");
        }
        return new Read(List.copyOf(read), read.isEmpty() ? "" : SentText.withoutPersonalData(question.toString()));
    }
}
