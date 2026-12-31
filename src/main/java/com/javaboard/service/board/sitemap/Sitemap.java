package com.javaboard.service.board.sitemap;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.board.SitemapPostRepository;
import com.javaboard.repository.board.SitemapPostRepository.OpenOn;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.OpeningCharge;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.common.KeptValue;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.common.SharedReads;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The site's sitemap for search engines: an index, one file with the home page and the boards, and a file for every
 * {@value #RANGE} post numbers. Only what a visitor may open is in it: no secret posts, no posts of boards visitors may
 * not read, that show only one's own posts, have no post pages or take points for reading, and none its skin closed.
 * <p>
 * It must cost little however many posts there are (user decision 2026-12-28), so nothing reads them all: a file reads its
 * own range by the primary key, once in {@code old-posts-kept}, and the last file, where new posts come, once in
 * {@code new-posts-kept}. Requests in between need no database. A file is kept for the boards it was read with, so when
 * boards or their permissions change every file is read again, at the latest after {@code boards-kept}.
 */
@Service
public class Sitemap {

    /** Post numbers in one file; the protocol allows 50,000 addresses, fewer keep each read and answer small. */
    static final int RANGE = 10_000;
    /** Files kept at most, about 200 KB each. */
    private static final int MOST_KEPT = 200;
    private static final Duration WAIT = Duration.ofSeconds(5);

    public static final String INDEX = "/sitemap.xml";
    public static final String BOARDS = "/sitemap-boards.xml";
    /** The files of posts: this, their number from 0 and {@code .xml}. */
    public static final String POSTS = "/sitemap-posts-";

    /** The ids of the boards whose posts are in it, in order. */
    private record Key(List<Long> boards, long file) {
    }

    private final BoardAccess access;
    private final BoardDirectory directory;
    private final BoardSkins skins;
    private final List<OpeningCharge> charges;
    private final ArticleSummaryRepository summaries;
    private final SitemapPostRepository posts;
    private final List<SitemapPages> pages;
    private final Duration newPostsKept;
    private final Duration oldPostsKept;
    private final KeptValue<List<Long>> boards;
    private final KeptValue<Long> lastPost;
    private final RecentCache<Key, SitemapPosts> files;
    private final SharedReads<Key> reads = new SharedReads<>(WAIT);

    public Sitemap(BoardAccess access, BoardDirectory directory, BoardSkins skins, List<OpeningCharge> charges,
                   ArticleSummaryRepository summaries, SitemapPostRepository posts, List<SitemapPages> pages,
                   @Value("${javaboard.sitemap.boards-kept:1m}") Duration boardsKept,
                   @Value("${javaboard.sitemap.new-posts-kept:1h}") Duration newPostsKept,
                   @Value("${javaboard.sitemap.old-posts-kept:1d}") Duration oldPostsKept) {
        this.access = access;
        this.directory = directory;
        this.skins = skins;
        this.charges = charges;
        this.summaries = summaries;
        this.posts = posts;
        this.pages = pages;
        this.newPostsKept = newPostsKept;
        this.oldPostsKept = oldPostsKept;
        this.boards = new KeptValue<>(boardsKept);
        this.lastPost = new KeptValue<>(newPostsKept);
        this.files = new RecentCache<>(MOST_KEPT, oldPostsKept);
    }

    /**
     * The index. It reads no posts: a file that is kept tells when its posts last changed (a search engine need not fetch
     * it again before that) and is left out when it has none; any other is listed as it is.
     */
    @Transactional(readOnly = true)
    public String index(String siteAddress) {
        var open = openBoards();
        long last = lastFile(open);
        var xml = SitemapXml.index(siteAddress, (int) last + 2).add(BOARDS, "", null);
        for (long file = 0; file <= last; file++) {
            var kept = files.get(new Key(open, file));
            if (kept.isEmpty() || kept.get().size() > 0) {
                xml.add(POSTS, file + ".xml", kept.map(SitemapPosts::lastChange).orElse(null));
            }
        }
        return xml.toString();
    }

    /** The home page, the boards whose list a visitor may see and the features' own pages. */
    @Transactional(readOnly = true)
    public String boards(String siteAddress) {
        var xml = SitemapXml.addresses(siteAddress, 50).add("/", "", null);
        access.menu(null).stream().flatMap(group -> group.boards().stream()).filter(BoardMenu.Item::everyPost)
                .forEach(board -> xml.add("/boards/", board.code(), null));
        pages.stream().flatMap(some -> some.paths().stream()).forEach(path -> xml.add(path, "", null));
        return xml.toString();
    }

    /** The posts of one file; empty when there is no such file. */
    @Transactional(readOnly = true)
    public Optional<String> posts(String siteAddress, long file) {
        var open = openBoards();
        long last = lastFile(open);
        if (file > last) {
            return Optional.empty();
        }
        var key = new Key(open, file);
        var found = reads.get(key, () -> files.get(key), () -> read(key, file == last ? newPostsKept : oldPostsKept));
        var xml = SitemapXml.addresses(siteAddress, found.size());
        for (int i = 0; i < found.size(); i++) {
            long id = found.ids()[i];
            var changed = Instant.ofEpochSecond(found.changedAt()[i]);
            directory.byId((long) found.boardIds()[i])
                    .ifPresent(board -> xml.add("/boards/" + board.code() + "/", id, changed));
        }
        return Optional.of(xml.toString());
    }

    private SitemapPosts read(Key key, Duration time) {
        var bySkin = new TreeMap<String, List<Long>>();
        key.boards().stream().map(directory::byId).flatMap(Optional::stream)
                .forEach(board -> bySkin.computeIfAbsent(board.skin(), skin -> new ArrayList<>()).add(board.id()));
        var open = new ArrayList<OpenOn>();
        bySkin.forEach((skin, ids) -> open.add(new OpenOn(ids, skins.of(skin).openPosts().orElse(null))));
        var read = SitemapPosts.of(posts.findRange(key.file() * RANGE, (key.file() + 1) * RANGE, open));
        files.put(key, read, time);
        return read;
    }

    /** The number of the last file, by the newest post's number; -1 when visitors may read no board or there is no post. */
    private long lastFile(List<Long> open) {
        long last = open.isEmpty() ? 0 : lastPost.get(() -> summaries.findLastId().orElse(0L));
        return last == 0 ? -1 : last / RANGE;
    }

    private List<Long> openBoards() {
        return boards.get(this::readOpenBoards);
    }

    private List<Long> readOpenBoards() {
        Set<Long> charging = charges.stream().flatMap(charge -> charge.closedToVisitors().stream())
                .collect(Collectors.toSet());
        return access.readable(null).stream().flatMap(group -> group.boards().stream())
                .filter(BoardMenu.Item::everyPost).map(BoardMenu.Item::id)
                .filter(id -> !charging.contains(id) && directory.byId(id).filter(this::hasPostPages).isPresent())
                .sorted().toList();
    }

    private boolean hasPostPages(BoardEntry board) {
        return skins.of(board.skin()).postPages();
    }
}
