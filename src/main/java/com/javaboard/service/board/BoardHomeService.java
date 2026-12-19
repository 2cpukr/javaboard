package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.board.skin.LatestSkins;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The home page's board content: the newest posts of every board the visitor may list, then each group with a
 * widget per board drawn by the board's latest-post skin ({@link LatestSkins}). Widgets are limited to the first
 * {@value #WIDGETS} boards in menu order. What every visitor sees alike is kept a while ({@link HomeCache}); boards
 * not kept are read together (their newest posts, then the authors and comment counts of all of them at once).
 */
@Service
public class BoardHomeService {

    static final int RECENT = 10;
    static final int WIDGETS = 12;

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final BoardRepository boards;
    private final LatestSkins skins;
    private final HomeCache cache;

    public BoardHomeService(BoardAccess access, ArticleQueryService articles, BoardRepository boards, LatestSkins skins,
                            HomeCache cache) {
        this.cache = cache;
        this.access = access;
        this.articles = articles;
        this.boards = boards;
        this.skins = skins;
    }

    /** One group of widgets on the home page. */
    public record GroupWidgets(String groupName, List<Widget> widgets) {
    }

    /**
     * One board's newest posts with the fragment of its latest-post skin (always from code) and what that fragment
     * needs besides the posts.
     */
    public record Widget(BoardMenu.Item board, List<ArticleRow> articles, String fragment, Map<String, Object> extras) {
    }

    /** What the home page shows. */
    public record Home(List<RecentArticle> recent, List<GroupWidgets> groups) {
    }

    @Transactional(readOnly = true)
    public Home home(Authentication authentication) {
        // Before any post is read: what is read is kept only if no board changed meanwhile (HomeCache.generation).
        var generation = cache.generation();
        var menu = access.menu(authentication);
        var boardIds = menu.stream().flatMap(group -> group.boards().stream()).map(BoardMenu.Item::id).toList();
        var shown = boardIds.subList(0, Math.min(WIDGETS, boardIds.size()));
        var entities = boards.findAllById(shown).stream().collect(Collectors.toMap(Board::getId, Function.identity()));
        var readable = readableIds(authentication);
        // Boards that list only one's own posts (1:1 문의) have no widget: nothing of them is shared.
        var keys = new LinkedHashMap<Long, HomeCache.WidgetKey>();
        for (var id : shown) {
            var board = entities.get(id);
            if (board != null && board.getListScope() == ListScope.ALL) {
                keys.put(id, new HomeCache.WidgetKey(id, readable.contains(id), skins.of(board.getLatestSkin()).posts()));
            }
        }
        var contents = contents(keys, entities, generation);
        var groups = new ArrayList<GroupWidgets>();
        for (var group : menu) {
            var widgets = group.boards().stream().filter(board -> contents.containsKey(board.id()))
                    .map(board -> new Widget(board, contents.get(board.id()).rows(),
                            skins.of(entities.get(board.id()).getLatestSkin()).widgetFragment(),
                            contents.get(board.id()).extras())).toList();
            if (!widgets.isEmpty()) {
                groups.add(new GroupWidgets(group.groupName(), widgets));
            }
        }
        var recentKey = boardIds.stream().sorted().toList();
        var recent = cache.recent(recentKey).orElseGet(() -> {
            var rows = articles.recent(boardIds, RECENT);
            cache.putRecent(recentKey, rows, generation);
            return rows;
        });
        return new Home(recent, groups);
    }

    /** Each widget's content: kept ones as they are, the others read together and kept. */
    private Map<Long, HomeCache.WidgetContent> contents(Map<Long, HomeCache.WidgetKey> keys, Map<Long, Board> entities,
                                                        long generation) {
        var contents = new HashMap<Long, HomeCache.WidgetContent>();
        var missing = new LinkedHashMap<Long, Integer>();
        keys.forEach((id, key) -> cache.widget(key).ifPresentOrElse(content -> contents.put(id, content),
                () -> missing.put(id, key.posts())));
        if (!missing.isEmpty()) {
            articles.recentPerBoard(missing).forEach((id, rows) -> {
                var key = keys.get(id);
                var content = new HomeCache.WidgetContent(rows,
                        skins.of(entities.get(id).getLatestSkin()).widgetExtras(entities.get(id), rows, key.canRead()));
                cache.putWidget(key, content, generation);
                contents.put(id, content);
            });
        }
        return contents;
    }

    private Set<Long> readableIds(Authentication authentication) {
        return access.readable(authentication).stream().flatMap(group -> group.boards().stream())
                .map(BoardMenu.Item::id).collect(Collectors.toSet());
    }
}
