package com.javaboard.service.linksummary;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.link.PostLinkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Puts the links of posts written before the site kept them ({@link PostLinkIndex}) in "오늘의 링크" too (user decision 2027-01-01): when
 * the site starts, the posts of the last {@value #DAYS} days that may have a link and have none listed are read once more, in the
 * background, each in a short transaction of its own. Nothing is asked of an AI: a link shows where it has a summary already.
 */
@Component
public class EarlierPostLinks {

    static final int DAYS = 30;
    private static final int BATCH = 200;
    private static final Logger log = LoggerFactory.getLogger(EarlierPostLinks.class);

    private final PostLinkRepository links;
    private final PostLinkIndex index;
    private final LinkSummarySettings settings;
    private final NewTransaction transaction;

    EarlierPostLinks(PostLinkRepository links, PostLinkIndex index, LinkSummarySettings settings, NewTransaction transaction) {
        this.links = links;
        this.index = index;
        this.settings = settings;
        this.transaction = transaction;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        if (settings.enabled()) {
            Thread.ofVirtual().name("earlier-post-links").start(() -> {
                try {
                    readAll();
                } catch (RuntimeException exception) {
                    log.warn("Could not go through the links of earlier posts", exception);
                }
            });
        }
    }

    public void readAll() {
        var since = Instant.now().minus(Duration.ofDays(DAYS));
        long after = 0;
        while (true) {
            var posts = links.findPostsWithoutLinks(since, after, Limit.of(BATCH));
            for (var post : posts) {
                try {
                    transaction.run(() -> index.read(post));
                } catch (RuntimeException exception) {
                    // Saved, or read by another server, meanwhile.
                    log.debug("Could not read the links of post {}", post, exception);
                }
            }
            if (posts.size() < BATCH) {
                return;
            }
            after = posts.getLast();
        }
    }
}
