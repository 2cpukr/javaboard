package com.javaboard.service.adcheck;

import com.javaboard.domain.report.ReportTarget;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.outbox.OutboxHandler;
import com.javaboard.service.report.AiReports;
import com.javaboard.service.system.AdminAlertLink;
import com.javaboard.service.system.AdminAlertLinkSource;
import com.javaboard.service.system.AdminAlerts;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Has the AI look at one queued post or comment ({@link AdSource}) and score how much it looks like an advertisement:
 * from one score on it is reported ({@link AiReports}), from a higher one closed as secret too, and people decide what
 * happens to it. What it could not look at is kept for later ({@link AdCheckBacklog}). A post is a stranger's text and
 * may try to give the AI orders, so the AI has nothing to use but its answer, and that is only a number and a short
 * reason shown as plain text.
 */
@Component
class AdChecker implements OutboxHandler, AdminAlertLinkSource {

    static final String KIND = "AD_CHECK";
    static final String LIMIT_ALERT = "AD_CHECK_LIMIT";

    private final Map<ReportTarget, AdSource> sources;
    private final PhotosToCheck photos;
    private final AiChat ai;
    private final AdCheckPrompts prompts;
    private final AdCheckBudget budget;
    private final AdCheckSettings settings;
    private final AdCheckBacklog backlog;
    private final AdminAlerts alerts;
    private final TransactionTemplate transaction;

    AdChecker(List<AdSource> sources, PhotosToCheck photos, AiChat ai, AdCheckPrompts prompts, AdCheckBudget budget,
              AdCheckSettings settings, AdCheckBacklog backlog, AdminAlerts alerts, TransactionTemplate transaction) {
        this.sources = sources.stream().collect(Collectors.toMap(AdSource::target, Function.identity()));
        this.photos = photos;
        this.ai = ai;
        this.prompts = prompts;
        this.budget = budget;
        this.settings = settings;
        this.backlog = backlog;
        this.alerts = alerts;
        this.transaction = transaction;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public String advice() {
        return "AI 서비스가 답하지 않습니다. 관리자 > AI 설정의 쓸 모델과 앱 로그를 확인하세요. 못 본 글은 남겨 두었다가 AI가 답하면 봅니다.";
    }

    @Override
    public List<AdminAlertLink> adminAlertLinks() {
        return List.of(new AdminAlertLink(LIMIT_ALERT, AdCheckAdminService.MENU, AdCheckSettings.PAGE, "AI 광고 글 찾기 보기"));
    }

    /** No transaction while the AI is waited for. */
    @Override
    public void send(String payload) {
        var what = LookedAt.of(payload);
        var asked = read(what);
        if (asked.isEmpty() || !ai.configured(settings.model())) {
            return;
        }
        if (!budget.take()) {
            backlog.keep(what);
            if (budget.firstRefusalToday()) {
                alerts.raise(LIMIT_ALERT, "ad-check", "AI 광고 글 찾기 하루 한도를 다 씀", "오늘 한도 " + settings.dailyLimit()
                        + "개를 다 썼습니다. 못 본 글은 남겨 두었다가 한도가 남을 때 봅니다. 자주 그러면 한도를 늘리세요.");
            }
            return;
        }
        try {
            look(what, asked.get());
        } catch (AiChat.Unavailable e) {
            budget.giveBack();
            throw e;
        } catch (AiChat.Refused e) {
            // AiChat has told the administrators; asking again changes nothing until they act.
            budget.giveBack();
            backlog.keep(what);
        }
    }

    /** No AI answered for a quarter of an hour. */
    @Override
    public void dropped(String payload) {
        backlog.keep(LookedAt.of(payload));
    }

    /** What the AI is asked about; empty when it is gone or not to be looked at. */
    Optional<AdSource.Asked> read(LookedAt what) {
        return transaction.execute(status -> sources.get(what.target()).read(what.id()));
    }

    /** Asks and reports what the AI takes for an advertisement; it does not wait any more then. */
    void look(LookedAt what, AdSource.Asked asked) {
        var shown = photos.read(asked.photos());
        var answer = ai.ask(settings.model(), prompts::rules, asked.words().question(), shown, AdVerdict.MAX_ANSWER_TOKENS);
        AdVerdict.of(answer).filter(found -> settings.reports(found.score())).ifPresent(found -> report(what, asked, found));
        backlog.forget(what);
    }

    /** Reports it if it still says what the AI read; an edit meanwhile has queued it again. */
    private void report(LookedAt what, AdSource.Asked asked, AdVerdict found) {
        var source = sources.get(what.target());
        transaction.executeWithoutResult(status -> source.lock(what.id(), asked).filter(asked::same)
                .ifPresent(now -> source.report(what.id(), found, settings.closes(found.score()))));
    }
}
