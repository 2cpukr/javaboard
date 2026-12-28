package com.javaboard.service.member.icon;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Keeps the icons members uploaded earlier in the size set now (user decision 2026-12-28): when the site starts (an
 * update may draw them differently) and whenever an administrator changes the size or switches icons on, those of
 * another size are drawn again from their large picture ({@link MemberIconPictures#redrawn}). In the background, one icon
 * after another, each in a short transaction of its own; one that fails is left as it is until the next time. What is to
 * be done shows in the files, so a stopped run is simply carried on by the next one.
 */
@Component
public class MemberIconResize {

    private static final Logger log = LoggerFactory.getLogger(MemberIconResize.class);
    private static final int BATCH = 500;

    private final UserProfileRepository profiles;
    private final MemberIconSettings settings;
    private final MemberIconPictures pictures;
    private final NewTransaction transaction;

    private boolean running;
    private boolean asked;

    MemberIconResize(UserProfileRepository profiles, MemberIconSettings settings, MemberIconPictures pictures,
                     NewTransaction transaction) {
        this.profiles = profiles;
        this.settings = settings;
        this.pictures = pictures;
        this.transaction = transaction;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        start();
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onSaved(SiteSettingChangedEvent event) {
        if (settings.evict(event.key())) {
            start();
        }
    }

    /** One run at a time; asked for during a run (the height, then the width), it goes through them once more. */
    private synchronized void start() {
        asked = true;
        if (!running) {
            running = true;
            Thread.ofVirtual().name("member-icon-resize").start(this::work);
        }
    }

    private synchronized boolean next() {
        running = asked;
        asked = false;
        return running;
    }

    private void work() {
        while (next()) {
            try {
                resizeAll();
            } catch (RuntimeException exception) {
                log.warn("Could not go through the nickname icons", exception);
            }
        }
    }

    /** Draws every icon of another size again; how many. */
    public int resizeAll() {
        int done = 0;
        int failed = 0;
        long after = 0;
        while (settings.enabled()) {
            var icons = profiles.findIconFilesAfter(after, Limit.of(BATCH));
            for (var icon : icons) {
                try {
                    done += resize(icon.userId(), icon.iconFile()) ? 1 : 0;
                } catch (RuntimeException exception) {
                    failed++;
                    log.debug("Could not redraw the nickname icon {}", icon.iconFile(), exception);
                }
            }
            if (icons.size() < BATCH) {
                break;
            }
            after = icons.getLast().userId();
        }
        if (done > 0 || failed > 0) {
            log.info("Nickname icons drawn again in the size set now: {}, failed: {}", done, failed);
        }
        return done;
    }

    private boolean resize(Long userId, String old) {
        var drawn = pictures.redrawn(old).orElse(null);
        if (drawn == null) {
            return false;
        }
        // Under a new name, as browsers and the app keep a file for good.
        var name = pictures.store(drawn);
        boolean replaced = false;
        try {
            replaced = transaction.get(() -> {
                // The member may have uploaded another or taken it away meanwhile.
                if (profiles.replaceIconFile(userId, old, name) == 0) {
                    return false;
                }
                pictures.deleteAfterCommit(old);
                return true;
            });
            return replaced;
        } finally {
            if (!replaced) {
                pictures.delete(name);
            }
        }
    }
}
