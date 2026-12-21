package com.javaboard.service.admin;

import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;

/**
 * The public ids of the active administrator accounts (a handful), for features that treat administrators apart on
 * member pages, such as blocking (members cannot block an administrator). Read once and kept for a minute
 * ({@code javaboard.admin.keys-cache-ttl}), so pages add no query; an administrator added or dismissed shows within that time.
 */
@Component
public class AdministratorKeys {

    private final AdminUserRepository admins;
    private record Known(Set<Long> ids, Set<String> keys) {
    }

    private final RecentCache<Boolean, Known> cache;

    public AdministratorKeys(AdminUserRepository admins,
                             @Value("${javaboard.admin.keys-cache-ttl:1m}") Duration cacheTtl) {
        this.admins = admins;
        this.cache = new RecentCache<>(1, cacheTtl);
    }

    /** The public ids of the active administrator accounts. */
    public Set<String> keys() {
        return known().keys();
    }

    /** Whether the member with this public id is an active administrator. */
    public boolean isAdministrator(String publicId) {
        return publicId != null && known().keys().contains(publicId);
    }

    /** Whether the member with this id is an active administrator. */
    public boolean isAdministrator(Long userId) {
        return userId != null && known().ids().contains(userId);
    }

    private Known known() {
        var cached = cache.get(Boolean.TRUE);
        if (cached.isPresent()) {
            return cached.get();
        }
        var ids = new java.util.HashSet<Long>();
        var keys = new java.util.HashSet<String>();
        for (var row : admins.findActiveUserKeys()) {
            ids.add(((Number) row[0]).longValue());
            keys.add((String) row[1]);
        }
        var known = new Known(Set.copyOf(ids), Set.copyOf(keys));
        cache.put(Boolean.TRUE, known);
        return known;
    }
}
