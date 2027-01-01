package com.javaboard.service.member;

import com.javaboard.domain.member.MemberPublicId;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.RequestMemo;
import com.javaboard.service.member.icon.MemberIconSettings;
import com.javaboard.service.member.level.LevelIconStore;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * How members are named next to what they wrote (board posts, comments): their nickname and level (administrators
 * count as the highest level, and one without a profile is named {@value #ADMINISTRATOR}). A member who has withdrawn
 * (or been purged: the empty former member keeps the nickname, {@code MemberPurgeService}) is still named by their
 * nickname next to their posts and comments, but {@link Author#gone() gone}: no level, no public id, and the member
 * menu says only "탈퇴한 회원입니다". Plain names ({@link #of}) say {@value #GONE} for them. Other
 * modules use this instead of reading member profiles themselves. A named member also carries their public id
 * ({@link MemberPublicId}), the only way pages and the app API point at them (the member menu).
 */
@Service
public class MemberDisplayNames {

    public static final String GONE = "탈퇴한 회원";
    public static final String ADMINISTRATOR = "관리자";

    /**
     * A member as shown next to what they wrote; {@code level} is {@code null} once they are gone, {@code key} (their
     * public id) is {@code null} when there is no member to point at (gone, a visitor's name, an administrator without
     * a profile). {@code profile}: the member has a public, non-empty profile text ({@code MemberBioService}), read in
     * the same query, so pages offer "프로필 보기" without reading anything more; always false while profiles are off
     * ({@link MemberBioSwitch}). {@code signature}: the member has a signature to show under their posts, read in the
     * same query; always false while signatures are off. {@code icon}: where the member's nickname icon is shown from, shown instead of the
     * name, {@code null} for none or while icons are off ({@code MemberIconSettings}), read in the same query.
     * {@code gone}: the member has withdrawn (or been purged); {@code name} is then their nickname.
     */
    public record Author(String name, Integer level, String key, boolean profile, boolean signature, String icon,
                         boolean gone) {

        public Author(String name, Integer level, String key, boolean profile, boolean signature, String icon) {
            this(name, level, key, profile, signature, icon, false);
        }

        public Author(String name, Integer level, String key) {
            this(name, level, key, false, false, null);
        }

        /** A withdrawn (or purged) member, by the nickname they had. */
        static Author withdrawn(String nickname) {
            return new Author(nickname, null, null, false, false, null, true);
        }

        /** Whether pages may offer this member's profile (a named member with a shown profile). */
        public boolean showsProfile() {
            return key != null && profile;
        }

        /** Whether this member's signature goes under their posts (a named member who wrote one). */
        public boolean showsSignature() {
            return key != null && signature;
        }

        static final Author NONE = new Author(GONE, null, null);

        /** A visitor's name (no member behind it). */
        public static Author guest(String name) {
            return new Author(name, null, null);
        }

        /** The author with this id, {@link #GONE} when there is none. */
        public static Author of(Map<Long, Author> authors, Long userId) {
            return userId == null ? NONE : authors.getOrDefault(userId, NONE);
        }
    }

    private final UserProfileRepository profiles;
    private final MemberLevels levels;
    private final AdminAccounts admins;
    private final MemberBioSwitch bioSwitch;
    private final MemberIconSettings iconSettings;
    private final LevelIconStore iconFiles;
    private final OpenedPersonal opened;

    public MemberDisplayNames(UserProfileRepository profiles, MemberLevels levels, AdminAccounts admins,
                              MemberBioSwitch bioSwitch, MemberIconSettings iconSettings, LevelIconStore iconFiles,
                              OpenedPersonal opened) {
        this.opened = opened;
        this.bioSwitch = bioSwitch;
        this.iconSettings = iconSettings;
        this.iconFiles = iconFiles;
        this.admins = admins;
        this.profiles = profiles;
        this.levels = levels;
    }

    /** The name of each id in one query; withdrawn members (and ids without a profile) map to {@value #GONE}. */
    @Transactional(readOnly = true)
    public Map<Long, String> of(Collection<Long> userIds) {
        var names = new HashMap<Long, String>();
        authors(userIds).forEach((id, author) -> names.put(id, author.gone() ? GONE : author.name()));
        return names;
    }

    /**
     * The name and level of each id in one query; ids without an active profile (and {@code null}) are left out. Ids
     * already looked up in this request (the post, then its comments) are not read again.
     */
    @Transactional(readOnly = true)
    public Map<Long, Author> authors(Collection<Long> userIds) {
        Map<Long, Optional<Author>> known = RequestMemo.get(MemberDisplayNames.class.getName() + ".authors", HashMap::new);
        var authors = new HashMap<Long, Author>();
        var ids = new ArrayList<Long>();
        userIds.stream().filter(Objects::nonNull).distinct().forEach(id -> {
            if (known.containsKey(id)) {
                known.get(id).ifPresent(author -> authors.put(id, author));
            } else {
                ids.add(id);
            }
        });
        if (!ids.isEmpty()) {
            boolean bios = bioSwitch.enabled();
            boolean signatures = bioSwitch.signaturesEnabled();
            boolean icons = iconSettings.enabled();
            for (var row : profiles.findNicknames(ids)) {
                boolean admin = ((Number) row[4]).longValue() > 0;
                authors.put((Long) row[0], row[2] == MemberStatus.WITHDRAWN ? Author.withdrawn((String) row[1])
                        : new Author((String) row[1], admin ? levels.highest() : (Integer) row[3], (String) row[5],
                                bios && Boolean.TRUE.equals(row[6]), signatures && Boolean.TRUE.equals(row[8]),
                                icons ? iconFiles.urlOf((String) row[7]) : null));
            }
            var missing = ids.stream().filter(id -> !authors.containsKey(id)).toList();
            if (!missing.isEmpty()) {
                admins.liveUserIds(missing).forEach(id -> authors.put(id, new Author(ADMINISTRATOR, levels.highest(), null)));
            }
            ids.forEach(id -> known.put(id, Optional.ofNullable(authors.get(id))));
        }
        return authors;
    }

    /** The name for one author, {@value #GONE} when there is none. */
    public static String nameOf(Map<Long, String> names, Long userId) {
        return userId == null ? GONE : names.getOrDefault(userId, GONE);
    }

    /** One member's nickname, {@code null} for nobody or a member who is gone. */
    public String known(Long userId) {
        return userId == null ? null : knownNameOf(of(List.of(userId)), userId);
    }

    /** The nickname in {@code names} ({@link #of}), {@code null} when the member is gone. */
    public static String knownNameOf(Map<Long, String> names, Long userId) {
        var name = nameOf(names, userId);
        return GONE.equals(name) ? null : name;
    }

    /**
     * {@link #nameOf} as the log screens show it to the signed-in administrator: whole when they opened the member
     * within the hour ({@link OpenedPersonal}), masked otherwise; a gone member stays {@value #GONE}.
     */
    public String shownNameOf(Map<Long, String> names, Long userId) {
        return opened.member(userId) ? nameOf(names, userId) : maskedNameOf(names, userId);
    }

    /** Whether {@link #shownNameOf} masked a nickname, so the row needs its "개인정보 보기". */
    public boolean masks(Map<Long, String> names, Long userId) {
        return knownNameOf(names, userId) != null && !opened.member(userId);
    }

    /** {@link #nameOf} masked for everyone ({@link MemberMask#nickname}); a gone member stays {@value #GONE}. */
    public static String maskedNameOf(Map<Long, String> names, Long userId) {
        var name = knownNameOf(names, userId);
        return name == null ? GONE : MemberMask.nickname(name);
    }

    /**
     * The account as admin screens name it masked (whole while the administrator has it open, {@link #shownNameOf}):
     * its nickname, or its username while it has none.
     */
    @Transactional(readOnly = true)
    public String masked(User user) {
        var nickname = known(user.getId());
        if (nickname == null) {
            return opened.username(user.getId(), user.getUsername());
        }
        return opened.member(user.getId()) ? nickname : MemberMask.nickname(nickname);
    }

    /** A member found by public id: their id (for the server only) and nickname. */
    public record Named(Long id, String nickname) {
    }

    /** The member (not withdrawn) with this public id; nothing for a malformed or unknown one. */
    @Transactional(readOnly = true)
    public Optional<Named> byPublicId(String publicId) {
        if (!MemberPublicId.wellFormed(publicId)) {
            return Optional.empty();
        }
        return profiles.findByPublicId(publicId).filter(profile -> profile.getUser().getStatus() != MemberStatus.WITHDRAWN)
                .map(profile -> new Named(profile.getUserId(), profile.getNickname()));
    }

    /** The nickname of the member with this public id; 404 for a malformed, unknown or withdrawn one (member app). */
    @Transactional(readOnly = true)
    public String nicknameByPublicId(String publicId) {
        return byPublicId(publicId).map(Named::nickname)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
    }

    /** The member with exactly this nickname (who is not withdrawn), for searching what they wrote. */
    @Transactional(readOnly = true)
    public Optional<Long> idOf(String nickname) {
        return profiles.findByNickname(nickname).filter(profile -> profile.getUser().getStatus() != MemberStatus.WITHDRAWN)
                .map(profile -> profile.getUserId());
    }
}
