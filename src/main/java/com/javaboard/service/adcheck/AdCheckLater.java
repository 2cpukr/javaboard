package com.javaboard.service.adcheck;

import com.javaboard.service.ai.AiChat;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Looks at what no AI has looked at yet ({@link AdCheckBacklog}), newest first, with what the day's new posts leave of
 * its limit ({@link AdCheckBudget#takeSpare}). Stops as soon as no AI answers, and tries again the next time.
 */
@Component
class AdCheckLater {

    /** The most looked at in one go; new ones are looked at meanwhile, in a line of their own. */
    static final int BATCH = 50;

    private final AdCheckBacklog backlog;
    private final AdChecker checker;
    private final AdCheckBudget budget;
    private final AdCheckSettings settings;
    private final AiChat ai;

    AdCheckLater(AdCheckBacklog backlog, AdChecker checker, AdCheckBudget budget, AdCheckSettings settings, AiChat ai) {
        this.backlog = backlog;
        this.checker = checker;
        this.budget = budget;
        this.settings = settings;
        this.ai = ai;
    }

    @JobLabel("AI가 못 본 글과 댓글 이어서 보기")
    @Scheduled(fixedDelayString = "${javaboard.ad-check.later-interval:10m}")
    public void work() {
        backlog.forgetOld();
        for (int i = 0; i < BATCH && ai.configured(settings.model()); i++) {
            var next = backlog.next();
            if (next.isEmpty()) {
                return;
            }
            var what = new LookedAt(next.get().getTargetType(), next.get().getTargetId());
            var asked = checker.read(what);
            if (asked.isEmpty()) {
                backlog.forget(what);
                continue;
            }
            if (!budget.takeSpare()) {
                return;
            }
            if (!backlog.claim(next.get())) {
                budget.giveBack();
                continue;
            }
            try {
                checker.look(what, asked.get());
            } catch (AiChat.Unavailable | AiChat.Refused e) {
                budget.giveBack();
                return;
            }
        }
    }
}
