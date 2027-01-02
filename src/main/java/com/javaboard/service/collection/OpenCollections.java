package com.javaboard.service.collection;

import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Which members have an open 내 글 모음, and where: the member menu of their name offers "모음 바로가기" (fragments/member ::
 * name, user decision 2027-01-02). Read once and kept for a minute ({@code javaboard.collection.open-cache-ttl}), so a
 * page full of names adds no query; a change on this server shows at once.
 */
@Component("openCollections")
public class OpenCollections {

    /** A member opened, closed or moved their collection. */
    record Changed() {
    }

    private final PostCollectionRepository collections;
    private final CollectionSwitch collectionSwitch;
    private final RecentCache<Boolean, Map<String, String>> cache;
    /** Counts changes, so what was read while one was being saved is not kept. */
    private long changes;

    public OpenCollections(PostCollectionRepository collections, CollectionSwitch collectionSwitch,
                           @Value("${javaboard.collection.open-cache-ttl:1m}") Duration cacheTtl) {
        this.collections = collections;
        this.collectionSwitch = collectionSwitch;
        this.cache = new RecentCache<>(1, cacheTtl);
    }

    /** The address of the open collection of the member with this public id; {@code null} for none. */
    public String path(String memberKey) {
        return memberKey == null || !collectionSwitch.enabled() ? null : known().get(memberKey);
    }

    private Map<String, String> known() {
        return cache.get(Boolean.TRUE).orElseGet(() -> {
            long before = changes();
            var paths = new HashMap<String, String>();
            for (var row : collections.findOpenAddresses()) {
                paths.put((String) row[0], "/moum/" + row[1]);
            }
            return keep(before, Map.copyOf(paths));
        });
    }

    private synchronized long changes() {
        return changes;
    }

    private synchronized Map<String, String> keep(long before, Map<String, String> paths) {
        if (changes == before) {
            cache.put(Boolean.TRUE, paths);
        }
        return paths;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public synchronized void onChanged(Changed event) {
        changes++;
        cache.removeIf(key -> true);
    }
}
