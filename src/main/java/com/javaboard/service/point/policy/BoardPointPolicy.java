package com.javaboard.service.point.policy;

import com.javaboard.dto.point.BoardPointRules;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.point.BoardPointSettingsService;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.PeriodText;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Each board's points (writing, reading, commenting, deleting), only for the open boards whose list the viewer may
 * see, so a hidden board's name is never shown, and the age after which a post's comments earn nothing.
 */
@Component
public class BoardPointPolicy implements PointPolicySection {

    private final BoardAccess access;
    private final BoardPointSettingsService boardPoints;
    private final PointSettings settings;

    public BoardPointPolicy(BoardAccess access, BoardPointSettingsService boardPoints, PointSettings settings) {
        this.access = access;
        this.boardPoints = boardPoints;
        this.settings = settings;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        var rows = new ArrayList<Row>();
        boolean negative = false;
        boolean commentEarns = false;
        var all = boardPoints.allRules();
        for (var group : access.menu(viewer)) {
            for (var board : group.boards()) {
                var rules = all.getOrDefault(board.id(), BoardPointRules.NONE);
                var items = items(rules);
                if (rules.enabled() && !items.isEmpty()) {
                    rows.add(new Row(board.name(), items));
                    negative |= rules.write() < 0 || rules.read() < 0 || rules.comment() < 0;
                    commentEarns |= rules.comment() > 0;
                }
            }
        }
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        var lines = new ArrayList<String>();
        lines.add("게시판마다 글쓰기, 글 읽기, 댓글 쓰기에 포인트를 주거나 씁니다. 글 읽기는 글마다 처음 한 번만 셉니다"
                + "(내 글은 무료).");
        var age = settings.commentArticleAge();
        if (commentEarns && !age.isZero()) {
            lines.add("쓴 지 " + PeriodText.text(age) + "이 지난 글에 댓글을 달면 댓글 포인트를 받지 않습니다.");
        }
        if (all.values().stream().anyMatch(rules -> rules.enabled() && rules.recommended() > 0)) {
            lines.add("추천 받기 포인트는 다른 회원이 내 글을 추천할 때마다 받고, 그 회원이 추천을 취소하거나 비추천으로 바꾸면 "
                    + "돌려놓습니다. 같은 회원의 추천으로는 한 번만 받습니다.");
        }
        if (negative) {
            lines.add("포인트를 쓰는 곳에서 포인트가 모자라면 글·댓글을 쓰거나 글을 읽을 수 없습니다.");
        }
        lines.add("내가 쓴 글이나 댓글을 지우면 게시판의 삭제 포인트만 적용합니다. 쓸 때 주거나 낸 포인트는 그대로입니다.");
        return Optional.of(new Section("boards", "게시판", List.copyOf(lines), List.copyOf(rows), null, null));
    }

    static List<String> items(BoardPointRules rules) {
        var items = new ArrayList<String>();
        add(items, "글쓰기", rules.write());
        add(items, "글 읽기", rules.read());
        add(items, "댓글 쓰기", rules.comment());
        add(items, "글 삭제", rules.articleDelete());
        add(items, "댓글 삭제", rules.commentDelete());
        add(items, "추천 받기", rules.recommended());
        return List.copyOf(items);
    }

    private static void add(List<String> items, String name, int points) {
        if (points != 0) {
            items.add(name + " " + PointText.signed(points));
        }
    }
}
