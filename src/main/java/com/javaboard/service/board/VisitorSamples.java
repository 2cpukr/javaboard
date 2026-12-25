package com.javaboard.service.board;

import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.stream.Collectors;

/**
 * A board's list and a post any visitor may open, for an administrator's screen that shows the site's pages as they
 * look (the banner form, {@code /admin/banners}): the newest such post and its board.
 */
@Service
public class VisitorSamples {

    private final BoardAccess access;
    private final BoardDirectory directory;
    private final BoardSkins skins;
    private final RecentPosts recent;

    public VisitorSamples(BoardAccess access, BoardDirectory directory, BoardSkins skins, RecentPosts recent) {
        this.access = access;
        this.directory = directory;
        this.skins = skins;
        this.recent = recent;
    }

    /** Their addresses; {@code null} for what visitors have none of. */
    public record Samples(String board, String post) {
    }

    @Transactional(readOnly = true)
    public Samples find() {
        // A board whose skin has no post pages (한줄 게시판) has a list but no post to show.
        var readable = access.readable(null).stream().flatMap(group -> group.boards().stream())
                .filter(board -> directory.byId(board.id()).filter(entry -> skins.of(entry.skin()).postPages()).isPresent())
                .map(board -> board.id()).collect(Collectors.toSet());
        var post = recent.page(null, null, 1).posts().stream()
                .filter(shown -> readable.contains(shown.boardId()) && !shown.article().secret()).findFirst();
        if (post.isPresent()) {
            var board = "/boards/" + post.get().boardCode();
            return new Samples(board, board + "/" + post.get().article().id());
        }
        return new Samples(access.menu(null).stream().flatMap(group -> group.boards().stream()).findFirst()
                .map(board -> "/boards/" + board.code()).orElse(null), null);
    }
}
