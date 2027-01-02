package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Purges withdrawn members for good: an administrator on the withdrawn list, or {@link MemberAutoPurge} once
 * {@code member.purge_after_days} have passed. Everything personal goes; what happens to each module's rows that point
 * at the member (deleted, kept with the link cleared, or kept) is up to that module's {@link MemberDataCleaner}. The
 * {@code users} row itself stays as an empty former member ({@link User#forget}): its id, public id and nickname, so
 * their posts and comments keep the nickname (and nobody else can take it), and a unique alias
 * ({@link FormerMemberAlias}) in place of the username, so their audit rows read as one unnamed person. Cannot be
 * undone; the username and email become free again.
 */
@Service
public class MemberPurgeService {

    public static final String OTHER_USERNAME = "이 회원의 아이디가 아닙니다. \"개인정보 보기\"로 아이디를 확인하고 전체를 입력하세요.";

    private final MemberLookup members;
    private final List<MemberDataCleaner> cleaners;
    private final FormerMemberAlias aliases;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    public MemberPurgeService(MemberLookup members, List<MemberDataCleaner> cleaners, FormerMemberAlias aliases,
                              CurrentAdmin currentAdmin, AuditRecorder auditRecorder, EntityManager entityManager,
                              ApplicationEventPublisher events) {
        this.events = events;
        this.members = members;
        this.cleaners = cleaners;
        this.aliases = aliases;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.entityManager = entityManager;
    }

    /**
     * Purged by the signed-in administrator (the withdrawn members list), who has to name the member by the whole
     * {@code username}: the list shows it masked, so they looked who it is first (audited, {@link MemberInfoViewService}).
     * The record keeps a little of that username, for a member who asks later why the account is gone; a purge by the
     * server keeps none.
     */
    @Transactional
    public void purge(Long memberId, String username) {
        currentAdmin.require();
        var user = members.require(memberId);
        // Locked: a restore of the same member at the same moment goes first or not at all.
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        if (user.getStatus() != MemberStatus.WITHDRAWN || user.getPurgedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "탈퇴 처리된 회원만 완전 삭제할 수 있습니다. 먼저 회원 관리에서 삭제하세요.");
        }
        if (!user.getUsername().equals(username.strip())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "username", OTHER_USERNAME);
        }
        var left = MemberMask.purgedUsername(user.getUsername());
        forget(user);
        auditRecorder.recordAdminAction(AuditAction.MEMBER_PURGE, String.valueOf(user.getId()), "member=" + left);
    }

    /** Purged by the server once the waiting days have passed; false when the member is not (or no longer) due. */
    @Transactional
    public boolean purgeWithdrawnBefore(Long memberId, Instant withdrawnBefore) {
        var user = entityManager.find(User.class, memberId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getStatus() != MemberStatus.WITHDRAWN || user.getPurgedAt() != null
                || user.getWithdrawnAt() == null || !user.getWithdrawnAt().isBefore(withdrawnBefore)) {
            return false;
        }
        forget(user);
        auditRecorder.recordSystemAction(AuditAction.MEMBER_PURGE, String.valueOf(user.getId()), "auto=true");
        return true;
    }

    /**
     * Cancels a sign-up never finished ({@link UnverifiedMemberCleanup}): the member is purged like a withdrawn one, and
     * the nickname goes too (the alias takes its place), since nobody could know them by it. False when the member is
     * not (or no longer) such a sign-up from before {@code joinedBefore}.
     */
    @Transactional
    public boolean cancelUnverified(Long memberId, Instant joinedBefore) {
        var user = entityManager.find(User.class, memberId);
        var profile = entityManager.find(UserProfile.class, memberId);
        if (user == null || !signUpUnfinished(user, profile) || !user.getCreatedAt().isBefore(joinedBefore)) {
            return false;
        }
        user.setStatus(MemberStatus.WITHDRAWN);
        user.setWithdrawnAt(Instant.now());
        events.publishEvent(new MemberLeavingEvent(memberId));
        forget(user);
        forgetNickname(user, profile);
        auditRecorder.recordSystemAction(AuditAction.MEMBER_PURGE, String.valueOf(user.getId()), "unverified=true");
        return true;
    }

    /**
     * Purges a member who stopped coming ({@code IdleMemberCleanup}): still active, last here before {@code lastVisitBefore},
     * and told before {@code noticedBefore} without coming since. Without a wait as a withdrawn member, as they were told
     * already. {@code nicknameToo}: a member who never wrote anything, whose nickname others may take. False when the
     * member is not (or no longer) such a one.
     */
    @Transactional
    public boolean purgeIdle(Long memberId, Instant lastVisitBefore, Instant noticedBefore, boolean nicknameToo) {
        // Locked: a sign-in at the same moment goes first (and keeps the member) or finds them gone.
        var user = entityManager.find(User.class, memberId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getStatus() != MemberStatus.ACTIVE || user.getPurgedAt() != null
                || !user.lastVisitAt().isBefore(lastVisitBefore) || user.getIdleNoticedAt() == null
                || !user.getIdleNoticedAt().isBefore(noticedBefore) || !user.lastVisitAt().isBefore(user.getIdleNoticedAt())) {
            return false;
        }
        var profile = entityManager.find(UserProfile.class, memberId);
        user.setStatus(MemberStatus.WITHDRAWN);
        user.setWithdrawnAt(Instant.now());
        events.publishEvent(new MemberLeavingEvent(memberId));
        forget(user);
        if (nicknameToo && profile != null) {
            forgetNickname(user, profile);
        }
        auditRecorder.recordSystemAction(AuditAction.MEMBER_PURGE, String.valueOf(user.getId()), "idle=true");
        return true;
    }

    /**
     * A member the {@link MemberLedger} notes as withdrawn ({@code at}) or purged, put back by a restored database:
     * withdrawn again (with the noted time) and, when {@code purge}, purged again, the nickname too when the database
     * has them as a sign-up never finished, as {@link #cancelUnverified} does (what they did after the backup is gone
     * with it). False when the database already shows it (or the member is not there).
     */
    @Transactional
    public boolean redo(Long memberId, Instant at, boolean purge) {
        var user = entityManager.find(User.class, memberId);
        if (user == null || user.getPurgedAt() != null || (!purge && user.getStatus() == MemberStatus.WITHDRAWN)) {
            return false;
        }
        var profile = entityManager.find(UserProfile.class, memberId);
        boolean unfinished = signUpUnfinished(user, profile);
        if (user.getStatus() != MemberStatus.WITHDRAWN) {
            user.setStatus(MemberStatus.WITHDRAWN);
            user.setWithdrawnAt(at);
            auditRecorder.recordSystemAction(AuditAction.MEMBER_DELETE, String.valueOf(user.getId()), "restored=true");
        }
        if (purge) {
            forget(user);
            if (unfinished) {
                forgetNickname(user, profile);
            }
            auditRecorder.recordSystemAction(AuditAction.MEMBER_PURGE, String.valueOf(user.getId()), "restored=true");
        }
        return true;
    }

    /** Signed up, but never verified the email: nobody could know them by their nickname. */
    private static boolean signUpUnfinished(User user, UserProfile profile) {
        return profile != null && user.getStatus() == MemberStatus.ACTIVE && user.getPurgedAt() == null && user.isSignupPending()
                && user.getMemberLevel() == 1 && profile.getEmail() != null && !Boolean.TRUE.equals(profile.getEmailVerified())
                && profile.getEmailVerifiedAt() == null;
    }

    /** After {@link #forget}: the alias in place of the nickname, which others may then take. */
    private void forgetNickname(User user, UserProfile profile) {
        entityManager.refresh(profile);
        profile.setNickname(user.getUsername());
    }

    private void forget(User user) {
        user.forget(aliases.next(), Instant.now());
        // Bulk statements bypass the persistence context, so write pending changes (the alias first) before them.
        entityManager.flush();
        cleaners.forEach(cleaner -> cleaner.clean(user.getId()));
    }
}
