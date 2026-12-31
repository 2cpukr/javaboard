package com.javaboard.service.adcheck;

import com.javaboard.service.ai.AiChat;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Finding advertisements with an AI (docs/features/05-ad-check.md): a post written or edited on a board that asks for it
 * ({@code Board.findsAds}) is queued, and {@link AdChecker} looks at it after the commit, so posting never waits for it.
 */
@Component
class AdCheck {

    private final AiChat ai;
    private final AdCheckSettings settings;
    private final OutboxQueue queue;

    AdCheck(AiChat ai, AdCheckSettings settings, OutboxQueue queue) {
        this.ai = ai;
        this.settings = settings;
        this.queue = queue;
    }

    @EventListener
    @Order(ArticleSavedEvent.AFTER_TEXT)
    public void onSaved(ArticleSavedEvent event) {
        if (event.board().findsAds() && ai.configured(settings.model())) {
            queue.add(AdChecker.KIND, String.valueOf(event.articleId()));
        }
    }
}
