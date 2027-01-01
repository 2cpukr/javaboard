package com.javaboard.service.aiuse;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDirectory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Under the privacy policy, the boards whose posts are sent to an AI now, by feature ({@link AiBoardUse}; user decision
 * 2027-01-01): which boards are chosen changes too often for the policy's own text. Only boards the reader may see are
 * named.
 */
@Service("aiBoards")
public class AiBoards {

    /** One feature with the names of its boards. */
    public record Use(String name, List<String> boards) {
    }

    /** @param more the reader is not signed in, so boards only members see may be missing */
    public record Shown(List<Use> uses, boolean more) {
    }

    private final List<AiBoardUse> uses;
    private final BoardAccess access;
    private final BoardDirectory directory;

    AiBoards(List<AiBoardUse> uses, BoardAccess access, BoardDirectory directory) {
        this.uses = uses.stream().sorted(Comparator.comparingInt(AiBoardUse::order)).toList();
        this.access = access;
        this.directory = directory;
    }

    /** For who is reading now; {@code null} when nothing is sent, or nothing they may know of. */
    public Shown shown() {
        return shownTo(SecurityContextHolder.getContext().getAuthentication()).orElse(null);
    }

    private Optional<Shown> shownTo(Authentication reader) {
        var used = uses.stream().filter(use -> use.boardIds().stream().anyMatch(this::open)).toList();
        if (used.isEmpty()) {
            return Optional.empty();
        }
        var visible = access.menu(reader).stream().flatMap(group -> group.boards().stream()).toList();
        var shown = used.stream().map(use -> named(use, visible)).filter(use -> !use.boards().isEmpty()).toList();
        boolean more = reader == null || reader instanceof AnonymousAuthenticationToken;
        return shown.isEmpty() && !more ? Optional.empty() : Optional.of(new Shown(shown, more));
    }

    private boolean open(Long boardId) {
        return directory.byId(boardId).filter(board -> board.open()).isPresent();
    }

    private static Use named(AiBoardUse use, List<BoardMenu.Item> visible) {
        var ids = use.boardIds();
        return new Use(use.name(), visible.stream().filter(board -> ids.contains(board.id())).map(BoardMenu.Item::name).toList());
    }
}
