package com.javaboard.service.report;

import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.board.BoardTodos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Reports the site's AI makes: listed with the members' ({@link BoardReport#isByAi}), handled the same way, once for a
 * post, and never counted against its author ({@link ReportLimits}).
 */
@Service
public class AiReports {

    /** The reason these reports give, with the score after it. */
    public static final String ADVERTISEMENT = "광고 의심";

    private final BoardReportRepository reports;
    private final ArticleRepository articles;
    private final BoardManagers managers;
    private final BoardTodos todos;
    private final AiHeldPosts held;

    public AiReports(BoardReportRepository reports, ArticleRepository articles, BoardManagers managers, BoardTodos todos,
                     AiHeldPosts held) {
        this.held = held;
        this.reports = reports;
        this.articles = articles;
        this.managers = managers;
        this.todos = todos;
    }

    /** Whether the AI reported this post before, however that was handled. */
    @Transactional(readOnly = true)
    public boolean has(Long articleId) {
        return reports.existsByTargetTypeAndTargetIdAndByAiTrue(ReportTarget.ARTICLE, articleId);
    }

    /**
     * Reports a post that is still there as an advertisement and tells the board's managers, unless a report of it
     * waits already.
     *
     * @param score how sure the AI is, 0 to 100
     * @param why   the AI's own words
     * @param close also closes it as secret, for its author and the managers only ({@link AiHeldPosts})
     */
    @Transactional
    public void advertisement(Long articleId, int score, String why, boolean close) {
        var found = articles.findById(articleId);
        if (found.isEmpty() || has(articleId)) {
            return;
        }
        var board = found.get().getBoard();
        boolean closes = close && !found.get().isSecret();
        var reason = ADVERTISEMENT + " " + score + "점" + (closes ? ", 비밀글로 바꿈" : "");
        var report = reports.saveAndFlush(BoardReport.byAi(found.get(), reason, why, closes));
        todos.changed();
        if (reports.countOpenOf(ReportTarget.ARTICLE, articleId) == 1) {
            managers.tell(board.getId(), NotificationType.REPORT, List.of(), report.getId(),
                    "/boards/" + board.getCode() + "/reports", ADVERTISEMENT + " 글, " + board.getName());
        }
        if (closes) {
            held.close(board, found.get(), score);
        }
    }
}
