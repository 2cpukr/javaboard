package com.javaboard.service.qna;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.point.policy.PointPolicySection;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The point policy's part on Q&A rewards: the fee and why there is one (user decision 2026-12-27), from the Q&A boards
 * whose list the viewer may see. Nothing without such a board or where none takes a fee.
 */
@Component
public class QnaPointPolicy implements PointPolicySection {

    private final BoardAccess access;
    private final BoardRepository boards;
    private final QnaBoardSkin skin;

    public QnaPointPolicy(BoardAccess access, BoardRepository boards, QnaBoardSkin skin) {
        this.access = access;
        this.boards = boards;
        this.skin = skin;
    }

    /** After the boards' own points. */
    @Override
    public int order() {
        return 22;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        var seen = access.menu(viewer).stream().flatMap(group -> group.boards().stream()).map(BoardMenu.Item::id)
                .collect(Collectors.toSet());
        var fees = boards.findBySkin(QnaBoardSkin.ID).stream().filter(board -> seen.contains(board.getId()))
                .map(skin::feePercent).toList();
        return line(fees).map(line -> Section.of("qna", "Q&A", List.of(line)));
    }

    /** One sentence for all boards, with the range where their fees differ. */
    static Optional<String> line(Collection<Integer> fees) {
        var sorted = new TreeSet<>(fees);
        if (sorted.isEmpty() || sorted.last() == 0) {
            return Optional.empty();
        }
        var fee = sorted.size() == 1 ? "수수료 " + sorted.last() + "%"
                : "게시판에 따라 수수료 " + sorted.first() + "~" + sorted.last() + "%";
        return Optional.of("Q&A 채택 포인트는 " + fee + "를 빼고 지급합니다. 회원끼리 포인트를 임의로 옮기는 것을 막기 위한 것입니다.");
    }
}
