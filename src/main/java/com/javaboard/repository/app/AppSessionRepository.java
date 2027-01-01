package com.javaboard.repository.app;

import com.javaboard.domain.app.AppSession;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.member.SessionAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AppSessionRepository extends JpaRepository<AppSession, Long> {

    /**
     * What checking a request's access token needs (every app and MCP request), in one query: the sign-in and its
     * member's account while they may still sign in (as {@code UserRepository#findActiveSessionAccount}).
     */
    record TokenCheck(Long id, Long userId, String passwordFingerprint, Instant accessExpiresAt, Long mcpClientId,
                      boolean mcpWrite, String passwordHash, Long activeAdminUserId, int memberLevel, String username, String nickname,
                      boolean otpEnabled, boolean githubLinked) {

        public SessionAccount account() {
            return new SessionAccount(passwordHash, activeAdminUserId, memberLevel, username, nickname, otpEnabled, githubLinked);
        }
    }

    default Optional<TokenCheck> findTokenCheck(String accessTokenHash) {
        // An administrator that is also a member uses the app as a member, so only administrator-only rows count here.
        return findTokenCheck(accessTokenHash, MemberStatus.ACTIVE, AdminRole.ADMIN_ONLY);
    }

    @Query("select new com.javaboard.repository.app.AppSessionRepository$TokenCheck(s.id, s.userId, "
            + "s.passwordFingerprint, s.accessExpiresAt, s.mcpClientId, s.mcpWrite, coalesce(u.passwordHash, ''), a.id, "
            + "u.memberLevel, u.username, p.nickname, case when u.totpEnabled = true then true else false end, case when u.githubId is not null then true else false end) "
            + "from AppSession s join User u on u.id = s.userId "
            + "left join AdminUser a on a.user = u and a.isActive = true and a.adminRole in :adminRoles "
            + "left join UserProfile p on p.userId = u.id "
            + "where s.accessTokenHash = :hash and u.status = :status")
    Optional<TokenCheck> findTokenCheck(@Param("hash") String accessTokenHash, @Param("status") MemberStatus status,
                                        @Param("adminRoles") Collection<AdminRole> adminRoles);

    /** Locked, so two refreshes with the same token cannot both pass. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppSession> findByRefreshTokenHash(String refreshTokenHash);

    /** The sign-in whose refresh tokens share this part, locked so a refresh going on finishes first. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppSession> findByTokenFamilyHash(String tokenFamilyHash);

    /** Sign-ins whose refresh token ran out; the app must sign in again anyway. */
    /** The member's devices that take app push. */
    List<AppSession> findByUserIdAndPushTokenIsNotNull(Long userId);

    /** Whether the member has a device that takes app push. */
    boolean existsByUserIdAndPushTokenIsNotNull(Long userId);

    /** Takes a push token off every sign-in (the device signed in again, or Firebase says it is gone). */
    @Modifying
    @Query("update AppSession s set s.pushToken = null where s.pushToken = :token")
    int clearPushToken(@Param("token") String token);

    /** The member's AI app sign-ins (MCP connector), last used first: {@code [id, app name, created, last used,
     * may write]}. */
    @Query("select s.id, s.deviceName, s.createdAt, s.updatedAt, s.mcpWrite from AppSession s "
            + "where s.userId = :userId and s.mcpClientId is not null order by s.updatedAt desc, s.id desc")
    List<Object[]> findMcpSignIns(@Param("userId") Long userId);

    /** AI app sign-ins of every member, last used first: {@code [id, userId, appName, createdAt, updatedAt,
     * may write]}. */
    @Query("select s.id, s.userId, s.deviceName, s.createdAt, s.updatedAt, s.mcpWrite from AppSession s "
            + "where s.mcpClientId is not null order by s.updatedAt desc, s.id desc")
    List<Object[]> findAllMcpSignIns(Pageable page);

    /** Whose AI app sign-in this is and the app's name: {@code [userId, appName]}. */
    @Query("select s.userId, s.deviceName from AppSession s where s.id = :id and s.mcpClientId is not null")
    List<Object[]> findMcpSignInOwner(@Param("id") Long id);

    /** The app name of one of the member's AI app sign-ins. */
    @Query("select s.deviceName from AppSession s where s.id = :id and s.userId = :userId and s.mcpClientId is not null")
    Optional<String> findMcpAppName(@Param("id") Long id, @Param("userId") Long userId);

    @Modifying
    @Query("delete from AppSession s where s.id = :id and s.userId = :userId and s.mcpClientId is not null")
    int deleteMcpSignIn(@Param("id") Long id, @Param("userId") Long userId);

    /** One of the member's app or AI app sign-ins; {@code mcpClientId} is {@code null} for the member app. */
    record Device(Long id, Long mcpClientId, String deviceName, String signInMethod, String userAgent, String ipAddress, Instant signedIn, Instant lastUsed) {
    }

    /** The member's app and AI app sign-ins that still work, last used first. */
    @Query("select new com.javaboard.repository.app.AppSessionRepository$Device(s.id, s.mcpClientId, s.deviceName, s.signInMethod, "
            + "s.userAgent, s.ipAddress, s.createdAt, s.updatedAt) from AppSession s where s.userId = :userId "
            + "and s.passwordFingerprint = :fingerprint and s.refreshExpiresAt > :now order by s.updatedAt desc, s.id desc")
    List<Device> findDevices(@Param("userId") Long userId, @Param("fingerprint") String passwordFingerprint,
                             @Param("now") Instant now);

    @Modifying
    @Query("delete from AppSession s where s.id = :id and s.userId = :userId")
    int deleteOwn(@Param("id") Long id, @Param("userId") Long userId);

    @Modifying
    @Query("delete from AppSession s where s.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);

    /** Ends the member's app and AI app sign-ins but {@code keepId}. */
    @Modifying
    @Query("delete from AppSession s where s.userId = :userId and s.id <> :keepId")
    int deleteByUserIdExcept(@Param("userId") Long userId, @Param("keepId") Long keepId);

    @Modifying
    @Query("delete from AppSession s where s.refreshExpiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
