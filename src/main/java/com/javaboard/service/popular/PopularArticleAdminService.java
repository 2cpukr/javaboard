package com.javaboard.service.popular;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.popular.PopularArticle;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.dto.popular.PopularArticleView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.popular.PopularArticleRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The popular post board for administrators (menu {@value #MENU}): its posts newest first, of all boards or one,
 * registered or blocked. Removing a post blocks it (so it is never registered again) and unblocking puts it back;
 * both are audited in the same transaction. A page costs a fixed number of queries.
 */
@Service
public class PopularArticleAdminService {

    public static final String MENU = "popular-articles";

    /** Which entries a page shows. */
    public enum Status {
        ALL(null), ACTIVE(false), BLOCKED(true);

        private final Boolean blocked;

        Status(Boolean blocked) {
            this.blocked = blocked;
        }
    }

    private final PopularArticleRepository popular;
    private final ArticleSummaryRepository articles;
    private final BoardDirectory boards;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public PopularArticleAdminService(PopularArticleRepository popular, ArticleSummaryRepository articles,
                                      BoardDirectory boards, MemberDisplayNames names, DisplayTime displayTime,
                                      AdminListSettings listSettings, CurrentAdmin currentAdmin,
                                      AuditRecorder auditRecorder) {
        this.popular = popular;
        this.articles = articles;
        this.boards = boards;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    /** All boards, for the board filter. */
    @Transactional(readOnly = true)
    public List<BoardEntry> boards() {
        return boards.all();
    }

    /** One page (1-based), of one board or all ({@code boardId} null). */
    @Transactional(readOnly = true)
    public Page<PopularArticleView> page(Long boardId, Status status, int page) {
        var rows = popular.page(boardId, status.blocked, PageRequest.of(Math.max(page, 1) - 1, listSettings.pageSize()));
        Map<Long, ArticleSummary> posts = articles.findAllById(rows.getContent().stream().map(PopularArticle::getArticleId).toList())
                .stream().collect(Collectors.toMap(ArticleSummary::getId, Function.identity()));
        Map<Long, BoardEntry> boardsById = boards().stream()
                .collect(Collectors.toMap(BoardEntry::id, Function.identity()));
        var authors = names.of(posts.values().stream().map(ArticleSummary::getAuthorId).toList());
        return rows.map(entry -> {
            var post = posts.get(entry.getArticleId());
            var board = boardsById.get(entry.getBoardId());
            return new PopularArticleView(entry.getId(), entry.getArticleId(), board.name(), post.getTitle(),
                    "/boards/" + board.code() + "/" + post.getId(), MemberDisplayNames.nameOf(authors, post.getAuthorId()),
                    post.getRecommendCount(), post.getViewCount(), entry.getReason().label(),
                    displayTime.format(entry.getCreatedAt()),
                    entry.isBlocked() ? displayTime.format(entry.getBlockedAt()) : null);
        });
    }

    /** Removes the post from the popular posts for good (blocked); recorded as {@code POPULAR_ARTICLE_BLOCK}. */
    @Transactional
    public void block(Long id) {
        var entry = find(id);
        if (!entry.isBlocked()) {
            entry.block(currentAdmin.require().getUser().getId());
            audit(AuditAction.POPULAR_ARTICLE_BLOCK, entry);
        }
    }

    /** Puts a blocked post back on the popular posts; recorded as {@code POPULAR_ARTICLE_UNBLOCK}. */
    @Transactional
    public void unblock(Long id) {
        var entry = find(id);
        if (entry.isBlocked()) {
            entry.unblock();
            audit(AuditAction.POPULAR_ARTICLE_UNBLOCK, entry);
        }
    }

    private void audit(AuditAction action, PopularArticle entry) {
        auditRecorder.recordAdminAction(action, String.valueOf(entry.getArticleId()), "board=" + entry.getBoardId());
    }

    private PopularArticle find(Long id) {
        return popular.findById(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "인기글을 찾을 수 없습니다."));
    }
}
