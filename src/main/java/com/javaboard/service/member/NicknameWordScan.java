package com.javaboard.service.member;

import com.javaboard.repository.member.NicknameText;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.wordfilter.WordFilterList;
import com.javaboard.service.wordfilter.WordScanItem;
import com.javaboard.service.wordfilter.WordScanPages;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.function.Predicate;

/**
 * Nicknames of the newest {@value #RECENT} members not yet purged, for the administrator's banned-word search (the
 * nickname list). A hit links to the admin member list searched for that nickname.
 */
@Component
public class NicknameWordScan implements WordScanSource {

    /** How many of the newest members' nicknames are searched. */
    public static final int RECENT = 100_000;

    private final UserProfileRepository profiles;

    public NicknameWordScan(UserProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public String kind() {
        return "nickname";
    }

    @Override
    public String label() {
        return "닉네임";
    }

    @Override
    public WordFilterList list() {
        return WordFilterList.NICKNAME;
    }

    @Override
    public int order() {
        return 30;
    }

    @Override
    public int scan(Predicate<WordScanItem> visitor) {
        return WordScanPages.scan(RECENT, (before, size) -> profiles.findNicknamesBefore(before, Limit.of(size)),
                NicknameText::userId, row -> new WordScanItem(row.nickname(), row.nickname(), "",
                        UriComponentsBuilder.fromPath("/admin/members").queryParam("q", row.nickname()).encode()
                                .build().toUriString(), row.createdAt()), visitor);
    }
}
