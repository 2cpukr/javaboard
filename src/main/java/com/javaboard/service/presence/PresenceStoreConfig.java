package com.javaboard.service.presence;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.presence.CurrentVisitorRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * The store {@code javaboard.presence.store} names. Chosen here at every start, not by a condition on the stores: the
 * jar's beans are worked out while building ({@code com.javaboard.config.PreparedStart}), before the server's settings
 * are known.
 */
@Configuration
class PresenceStoreConfig {

    @Bean
    PresenceStore presenceStore(@Value("${javaboard.presence.store:db}") String store, CurrentVisitorRepository visitors,
                                UpdateOrInsert updateOrInsert, NewTransaction transaction, StringRedisTemplate redis) {
        return switch (store.trim()) {
            case "db" -> new DatabasePresenceStore(visitors, updateOrInsert, transaction);
            case "redis" -> new RedisPresenceStore(redis);
            default -> throw new IllegalArgumentException("javaboard.presence.store must be db or redis: " + store);
        };
    }
}
