package com.javaboard.service.adcheck;

import com.javaboard.domain.board.Article;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.admin.AdministratorKeys;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.board.BoardManagers;
import com.javaboard.service.outbox.OutboxHandler;
import com.javaboard.service.report.AiReports;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * Has the AI look at one queued post and score how much it looks like an advertisement: from one score on it is reported
 * ({@link AiReports}), from a higher one closed as secret too, and people decide what happens to it. Not looked at: secret posts, posts of administrators and of the board's managers, and a
 * post the AI reported before. A post is a stranger's text and may try to give the AI orders, so the AI has nothing to
 * use but its answer, and that is only a number and a short reason shown as plain text.
 */
@Component
class AdChecker implements OutboxHandler {

    static final String KIND = "AD_CHECK";

    private final ArticleRepository articles;
    private final AiReports reports;
    private final AdministratorKeys administrators;
    private final BoardManagers managers;
    private final AiChat ai;
    private final AdCheckPrompts prompts;
    private final AdCheckBudget budget;
    private final AdCheckSettings settings;
    private final TransactionTemplate transaction;

    AdChecker(ArticleRepository articles, AiReports reports, AdministratorKeys administrators, BoardManagers managers,
              AiChat ai, AdCheckPrompts prompts, AdCheckBudget budget, AdCheckSettings settings,
              TransactionTemplate transaction) {
        this.settings = settings;
        this.articles = articles;
        this.reports = reports;
        this.administrators = administrators;
        this.managers = managers;
        this.ai = ai;
        this.prompts = prompts;
        this.budget = budget;
        this.transaction = transaction;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public String advice() {
        return "AI 서비스가 답하지 않습니다. 관리자 > AI 설정의 쓸 모델과 앱 로그를 확인하세요.";
    }

    /** What the AI is asked about, and where it stands. */
    private record Asked(Long boardId, PostToCheck post) {
    }

    /** No transaction while the AI is waited for. */
    @Override
    public void send(String payload) {
        var articleId = Long.valueOf(payload);
        Optional<Asked> asked = transaction.execute(status -> articles.findById(articleId).filter(this::looksAt)
                .map(article -> new Asked(article.getBoard().getId(), PostToCheck.of(article))));
        if (asked == null || asked.isEmpty() || !ai.configured(settings.model()) || !budget.take()) {
            return;
        }
        try {
            AdVerdict.of(ai.ask(settings.model(), prompts::rules, asked.get().post().question(), AdVerdict.MAX_ANSWER_TOKENS))
                    .filter(found -> settings.reports(found.score())).ifPresent(found -> report(articleId, asked.get(), found));
        } catch (AiChat.Unavailable e) {
            budget.giveBack();
            throw e;
        } catch (AiChat.Refused e) {
            // AiChat has told the administrators; asking again changes nothing until they act.
            return;
        }
    }

    /**
     * Reports the post if it still says what the AI read; an edit meanwhile has queued it again. Locked as an edit locks
     * it, so that none comes in between.
     */
    private void report(Long articleId, Asked asked, AdVerdict found) {
        transaction.executeWithoutResult(status -> articles.lockOnBoard(asked.boardId(), articleId)
                .filter(now -> looksAt(now) && PostToCheck.of(now).sameWords(asked.post()))
                .ifPresent(now -> reports.advertisement(articleId, found.score(), found.reason(), settings.closes(found.score()))));
    }

    private boolean looksAt(Article article) {
        var board = article.getBoard();
        return board.findsAds() && !article.isSecret() && !administrators.isAdministrator(article.getAuthorId())
                && !reports.has(article.getId()) && !managers.of(board.getId()).contains(article.getAuthorId());
    }
}
