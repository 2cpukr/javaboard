package com.javaboard.service.member;

import com.javaboard.domain.member.MyBoardsShape;
import com.javaboard.dto.member.MemberCardView;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.CheckedAccount;
import com.javaboard.service.member.icon.MemberIconService;
import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.domain.member.UserProfile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * The profile card of the signed-in account on the site pages (nickname, username, groups). On a signed-in page the
 * session check has already read the account ({@link CheckedAccount}), so only the groups are read.
 */
@Service
public class MemberCardService {

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final ActiveGroups activeGroups;
    private final MemberLevels levels;
    private final MemberIconService icons;

    public MemberCardService(UserRepository userRepository, UserProfileRepository profileRepository,
                             ActiveGroups activeGroups, MemberLevels levels, MemberIconService icons) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.activeGroups = activeGroups;
        this.levels = levels;
        this.icons = icons;
    }

    /** Empty when the account no longer exists. Deactivated groups are left out. */
    @Transactional(readOnly = true)
    public Optional<MemberCardView> card(Long userId, boolean admin) {
        var account = CheckedAccount.of(userId).or(() -> userRepository.findById(userId)
                .map(user -> new CheckedAccount(userId, user.getMemberLevel(), user.getUsername(),
                        profileRepository.findById(userId).map(UserProfile::getNickname).orElse(null),
                        Boolean.TRUE.equals(user.getTotpEnabled()), user.githubLinked())));
        return account.map(found -> new MemberCardView(found.username(),
                found.nickname() == null ? found.username() : found.nickname(), activeGroups.of(userId), admin,
                admin ? levels.highest() : found.memberLevel(), icons.largeUrl(iconFile(found)), oneAdsense(found),
                found.nickname() == null ? null : UserProfile.pickedKeys(myBoards(found)), myBoardsShape(found)));
    }

    private String iconFile(CheckedAccount account) {
        return account.counters() == null ? profileRepository.findIconFile(account.userId()).orElse(null)
                : account.counters().iconFile();
    }

    private String myBoards(CheckedAccount account) {
        return account.counters() == null ? profileRepository.findMyBoards(account.userId()).orElse(null)
                : account.counters().myBoards();
    }

    private MyBoardsShape myBoardsShape(CheckedAccount account) {
        var chosen = account.counters() == null ? profileRepository.findMyBoardsShape(account.userId()).orElse(null)
                : account.counters().myBoardsShape();
        return chosen == null ? MyBoardsShape.TOP : chosen;
    }

    private boolean oneAdsense(CheckedAccount account) {
        return account.counters() == null ? profileRepository.findOneAdsense(account.userId()).orElse(false)
                : account.counters().oneAdsense();
    }
}
