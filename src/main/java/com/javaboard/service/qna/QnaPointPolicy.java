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
import java.util.stream.Stream;

/**
 * The point policy's part on Q&A rewards: the fee and why there is one (user decision 2026-12-27), until when an answer
 * is paid and what deleting a question gives back, from the Q&A boards
 * whose list the viewer may see. Nothing without such a board.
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
        var asked = boards.findBySkin(QnaBoardSkin.ID).stream().filter(board -> seen.contains(board.getId())).toList();
        var lines = Stream.of(line(asked.stream().map(skin::feePercent).toList()),
                        daysLine(asked.stream().map(skin::paidDays).toList()),
                        refundLine(asked.stream().map(skin::refundPercent).toList()))
                .flatMap(Optional::stream).toList();
        return lines.isEmpty() ? Optional.empty() : Optional.of(Section.of("qna", "Q&A", lines));
    }

    /** Until when an answer is paid; nothing where no board has a limit. */
    static Optional<String> daysLine(Collection<Long> days) {
        var limits = new TreeSet<>(days);
        boolean some = limits.remove(0L);
        if (limits.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of((some || limits.size() > 1 ? "게시판에 따라 " : "") + "질문한 지 " + limits.first()
                + (limits.size() > 1 ? "~" + limits.last() : "") + "일이 지나 채택된 답변에는 Q&A 채택 포인트를 지급하지 않습니다.");
    }

    /** What deleting a question gives back; nothing where all of it comes back. */
    static Optional<String> refundLine(Collection<Integer> percents) {
        var sorted = new TreeSet<>(percents);
        if (sorted.isEmpty() || sorted.first() == 100) {
            return Optional.empty();
        }
        if (sorted.last() == 0) {
            return Optional.of("채택 전에 질문이 삭제되면 건 포인트는 돌려받을 수 없습니다.");
        }
        return Optional.of("채택 전에 질문이 삭제되면 " + (sorted.size() > 1 ? "게시판에 따라 " + sorted.first() + "~" : "건 포인트의 ")
                + sorted.last() + "%를 돌려받습니다.");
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
