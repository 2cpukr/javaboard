package com.javaboard.service.block;

import com.javaboard.domain.security.AccessBlock;
import com.javaboard.repository.security.AccessBlockRepository;
import com.javaboard.service.common.KeptValue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;

/**
 * The rules built from the blocks of one {@code block_type}, read at most every {@code ttl} and again after
 * {@link #clear()} (call it on {@link AccessBlocksChangedEvent}). When the blocks cannot be read, the last rules stay
 * ({@link KeptValue}),
 * or {@code empty} before the first read, so a database problem never blocks everybody.
 */
public final class CachedBlocks<T> {

    private static final Logger log = LoggerFactory.getLogger(CachedBlocks.class);

    private final AccessBlockRepository blocks;
    private final String type;
    private final Function<List<AccessBlock>, T> build;
    private final T empty;
    private final KeptValue<T> kept;

    public CachedBlocks(AccessBlockRepository blocks, String type, Duration ttl, Function<List<AccessBlock>, T> build, T empty) {
        this.blocks = blocks;
        this.type = type;
        this.build = build;
        this.empty = empty;
        this.kept = new KeptValue<>(ttl);
    }

    public T get(Instant now) {
        try {
            return kept.get(now, () -> build.apply(blocks.findByBlockTypeOrderByIdDesc(type)));
        } catch (RuntimeException e) {
            log.warn("Could not read the {} blocks: {}", type, e.toString());
            return empty;
        }
    }

    public void clear() {
        kept.clear();
    }
}
