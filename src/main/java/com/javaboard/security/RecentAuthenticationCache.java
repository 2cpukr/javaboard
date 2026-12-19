package com.javaboard.security;

import com.javaboard.repository.member.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers successful sign-ins for a short while, so HTTP Basic clients (which send the password with every
 * request) do not pay a BCrypt check each time. Entries are keyed by an HMAC of username and password under a
 * random per-process key, so the password itself is never stored. A hit is trusted only while the account is still
 * ACTIVE, its password hash unchanged and its administrator row the same (one cheap query), so password changes,
 * blocking, withdrawal and appointing or dismissing an administrator take effect at once; the administrator role is
 * checked separately on every request.
 */
@Component
public class RecentAuthenticationCache {

    private static final int MAX_ENTRIES = 1_000;

    private record Entry(DatabaseUserPrincipal principal, String passwordFingerprint, Instant expiresAt) {
    }

    private final UserRepository userRepository;
    private final Duration ttl;
    private final Clock clock;
    private final SecretKeySpec key;
    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    @Autowired
    public RecentAuthenticationCache(UserRepository userRepository,
                                     @Value("${javaboard.security.login.success-cache-ttl:5m}") Duration ttl) {
        this(userRepository, ttl, Clock.systemUTC());
    }

    RecentAuthenticationCache(UserRepository userRepository, Duration ttl, Clock clock) {
        this.userRepository = userRepository;
        this.ttl = ttl;
        this.clock = clock;
        var secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        this.key = new SecretKeySpec(secret, "HmacSHA256");
    }

    /** A fresh authentication for a username and password that signed in recently, or {@code null}. */
    Authentication find(Authentication attempt) {
        if (ttl.isZero() || !(attempt.getCredentials() instanceof String password)) {
            return null;
        }
        var cacheKey = cacheKey(attempt.getName(), password);
        var entry = entries.get(cacheKey);
        if (entry == null) {
            return null;
        }
        boolean stillValid = clock.instant().isBefore(entry.expiresAt()) && userRepository
                .findActiveSessionAccount(entry.principal().getUserId())
                .map(account -> SessionAccountGuard.fingerprint(account.passwordHash()).equals(entry.passwordFingerprint())
                        // An administrator dismissed (or appointed) since then signs in afresh as what it is now.
                        && Objects.equals(account.activeAdminUserId(), entry.principal().getAdminUserId()))
                .orElse(false);
        if (!stillValid) {
            entries.remove(cacheKey, entry);
            return null;
        }
        var result = UsernamePasswordAuthenticationToken.authenticated(entry.principal(), null,
                entry.principal().getAuthorities());
        result.setDetails(attempt.getDetails());
        return result;
    }

    /** Remembers a sign-in the password check just accepted (before its credentials are erased). */
    void remember(Authentication attempt, Authentication result) {
        if (ttl.isZero() || !(attempt.getCredentials() instanceof String password)
                || !(result.getPrincipal() instanceof DatabaseUserPrincipal principal) || principal.getPassword() == null) {
            return;
        }
        var now = clock.instant();
        if (entries.size() >= MAX_ENTRIES) {
            entries.values().removeIf(entry -> !now.isBefore(entry.expiresAt()));
            if (entries.size() >= MAX_ENTRIES) {
                return;
            }
        }
        entries.put(cacheKey(attempt.getName(), password),
                new Entry(principal, SessionAccountGuard.fingerprint(principal.getPassword()), now.plus(ttl)));
    }

    void clear() {
        entries.clear();
    }

    private String cacheKey(String username, String password) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal((username + '\0' + password).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
