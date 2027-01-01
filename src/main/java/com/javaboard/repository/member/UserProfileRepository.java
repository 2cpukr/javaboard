package com.javaboard.repository.member;

import com.javaboard.domain.member.MyBoardsShape;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import com.javaboard.domain.member.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {

    /** Locks the member's profile row until the transaction ends ({@code MemberWriteGate}); empty without a profile. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p.userId from UserProfile p where p.userId = :userId")
    Optional<Long> lockRow(@Param("userId") Long userId);

    boolean existsByEmail(String email);

    boolean existsByUserIdAndEmail(Long userId, String email);

    Optional<UserProfile> findByEmail(String email);

    /** Members not withdrawn whose email ends in one of the two ({@code %@test.com}, {@code %.test.com}). Reads every member. */
    @Query("select count(p) from UserProfile p where (lower(p.email) like :at or lower(p.email) like :below) "
            + "and p.user.status <> com.javaboard.domain.member.MemberStatus.WITHDRAWN")
    long countByEmailLike(String at, String below);

    boolean existsByNickname(String nickname);

    Optional<UserProfile> findByNickname(String nickname);

    @Query("select p.user.username from UserProfile p where p.nickname = :nickname")
    Optional<String> findUsernameByNickname(String nickname);

    /** The account's id for a typed nickname, without reading the row. */
    @Query("select p.userId from UserProfile p where p.nickname = :nickname")
    Optional<Long> findIdByNickname(String nickname);

    /** Whether a profile's nickname reads the same ({@code NicknameLook.key}). */
    boolean existsByNicknameKey(String nicknameKey);

    /** Profiles made before nickname keys (V91), a batch after {@code afterId}: user id and nickname. */
    @Query("select p.userId, p.nickname from UserProfile p where p.nicknameKey is null and p.userId > :afterId order by p.userId")
    List<Object[]> findWithoutNicknameKey(Long afterId, org.springframework.data.domain.Pageable page);

    @Modifying
    @Query("update UserProfile p set p.nicknameKey = :key where p.userId = :userId")
    int assignNicknameKey(Long userId, String key);

    /** Profiles with these exact nicknames whose accounts are ACTIVE members or administrators, not the top administrator. */
    @Query("select p from UserProfile p join fetch p.user u where p.nickname in :nicknames "
            + "and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE "
            + "and not exists (select a.id from AdminUser a where a.user = u "
            + "and a.adminRole = com.javaboard.domain.security.AdminRole.SUPER_ADMIN)")
    List<UserProfile> findActiveByNickname(Collection<String> nicknames);

    /**
     * Nickname, account status, member level, whether the account is an administrator's, public id and whether it has
     * a public profile text, the nickname icon file and whether it has a signature, per user id.
     */
    @Query("select p.userId, p.nickname, u.status, u.memberLevel, "
            + "(select count(a.id) from AdminUser a where a.user = u), u.publicId, p.bioShown, p.iconFile, p.signatureShown "
            + "from UserProfile p join p.user u "
            + "where p.userId in :userIds")
    List<Object[]> findNicknames(Collection<Long> userIds);

    /** Only the nicknames ({@code [id, nickname]} rows), for lists that name members to an administrator. */
    @Query("select p.userId, p.nickname from UserProfile p where p.userId in :userIds and p.nickname is not null")
    List<Object[]> findNicknameTexts(Collection<Long> userIds);

    /** Marks whether the member's profile text is shown to others (only {@code MemberBioService}). */
    @Modifying
    @Query("update UserProfile p set p.bioShown = :shown where p.userId = :userId")
    int markBioShown(Long userId, boolean shown);

    /** Marks whether the member has a signature to show under their posts (only {@code MemberBioService}). */
    @Modifying
    @Query("update UserProfile p set p.signatureShown = :shown where p.userId = :userId")
    int markSignatureShown(Long userId, boolean shown);

    /** The member's nickname icon file, if any (only this column). */
    @Query("select p.iconFile from UserProfile p where p.userId = :userId and p.iconFile is not null")
    Optional<String> findIconFile(Long userId);

    /** Sets or clears the member's nickname icon (only {@code MemberIconService}). */
    @Modifying
    @Query("update UserProfile p set p.iconFile = :iconFile where p.userId = :userId")
    int changeIconFile(Long userId, String iconFile);

    /** Sets the icon a member uploaded, unless an administrator took icons away from them: 0 then. */
    @Modifying
    @Query("update UserProfile p set p.iconFile = :iconFile where p.userId = :userId and p.iconBanned = false")
    int putIconFile(Long userId, String iconFile);

    /** A member's nickname icon file. */
    record IconFile(Long userId, String iconFile) {
    }

    /** The next members with a nickname icon, by id (only these columns). */
    @Query("select new com.javaboard.repository.member.UserProfileRepository$IconFile(p.userId, p.iconFile) from UserProfile p "
            + "where p.iconFile is not null and p.userId > :after order by p.userId")
    List<IconFile> findIconFilesAfter(long after, Limit limit);

    /** Puts another file in place of this one; 0 when the member has a different icon, or none, by now. */
    @Modifying
    @Query("update UserProfile p set p.iconFile = :iconFile where p.userId = :userId and p.iconFile = :old")
    int replaceIconFile(Long userId, String old, String iconFile);

    /** Whether an administrator took nickname icons away from the member. */
    @Query("select count(p) > 0 from UserProfile p where p.userId = :userId and p.iconBanned = true")
    boolean isIconBanned(Long userId);

    /** Takes nickname icons away from the member or gives them back (only {@code MemberIconService}); 0 when it is so already. */
    @Modifying
    @Query("update UserProfile p set p.iconBanned = :banned where p.userId = :userId and p.iconBanned <> :banned")
    int banIcon(Long userId, boolean banned);

    /** The profile of the account with this public id. */
    @Query("select p from UserProfile p join fetch p.user u where u.publicId = :publicId")
    Optional<UserProfile> findByPublicId(String publicId);

    /** Members who keep their posts and comments away from AI apps (MCP connector): {@code [userId, publicId]}. */
    @Query("select p.userId, u.publicId from UserProfile p join p.user u where p.mcpHidden = true")
    List<Object[]> findMcpHidden();

    @Query("select p.linksToldOnly from UserProfile p where p.userId = :userId")
    Optional<Boolean> findLinksToldOnly(Long userId);

    @Modifying
    @Query("update UserProfile p set p.linksToldOnly = :told where p.userId = :userId")
    int updateLinksToldOnly(Long userId, boolean told);

    @Query("select p.mcpHidden from UserProfile p where p.userId = :userId")
    Optional<Boolean> findMcpHidden(Long userId);

    /** Only {@code McpHiddenMembers}. */
    @Modifying
    @Query("update UserProfile p set p.mcpHidden = :hidden where p.userId = :userId")
    int updateMcpHidden(Long userId,
                        boolean hidden);

    @Query("select p.oneAdsense from UserProfile p where p.userId = :userId")
    Optional<Boolean> findOneAdsense(Long userId);

    /** Only {@code OneAdsense}. */
    @Modifying
    @Query("update UserProfile p set p.oneAdsense = :one where p.userId = :userId")
    int updateOneAdsense(Long userId, boolean one);

    @Query("select p.myBoards from UserProfile p where p.userId = :userId")
    Optional<String> findMyBoards(Long userId);

    /** Only {@code MyBoards}. */
    @Modifying
    @Query("update UserProfile p set p.myBoards = :boards where p.userId = :userId")
    int updateMyBoards(Long userId, String boards);

    @Query("select p.myBoardsShape from UserProfile p where p.userId = :userId")
    Optional<MyBoardsShape> findMyBoardsShape(Long userId);

    @Modifying
    @Query("update UserProfile p set p.myBoardsShape = :shape where p.userId = :userId")
    int updateMyBoardsShape(Long userId, MyBoardsShape shape);

    /** Active members (accounts with a profile), for the admin dashboard's summary. */
    @Query("select count(p) from UserProfile p where p.user.status = com.javaboard.domain.member.MemberStatus.ACTIVE")
    long countActiveMembers();

    /** Active members that joined since {@code since} ({@code idx_users_created}). */
    @Query("select count(p) from UserProfile p where p.user.status = com.javaboard.domain.member.MemberStatus.ACTIVE "
            + "and p.user.createdAt >= :since")
    long countActiveMembersJoinedSince(@Param("since") Instant since);

    /** Nicknames of members not yet purged, below a member id, newest first, for the banned-word search. */
    @Query("select new com.javaboard.repository.member.NicknameText(p.userId, p.nickname, u.createdAt) "
            + "from UserProfile p join p.user u where p.userId < :before and u.purgedAt is null order by p.userId desc")
    List<NicknameText> findNicknamesBefore(@Param("before") Long before, Limit limit);
}
