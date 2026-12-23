package com.javaboard.service.board.inquiry;

import com.javaboard.domain.board.Board;
import com.javaboard.security.GuessLimiter;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Finds a visitor's 상담 문의 by contact and password ({@link GuestInquiryMine#find}) with a limit on wrong tries per
 * board and contact ({@link GuessLimiter}), so someone who knows a contact cannot guess its password from many
 * addresses (user decision 2026-12-21). Administrators set how many wrong tries ({@value #FAILURES_KEY}, default 5)
 * lock the contact for how long ({@value #LOCK_KEY}, default 15 minutes, doubled for each further lock within a day).
 */
@Service
public class GuestInquiryFinder implements SiteSettingDefinitions, AppliedLimits {

    public static final String FAILURES_KEY = "board.inquiry_lookup_failures";
    public static final String LOCK_KEY = "board.inquiry_lookup_lock_minutes";
    static final NumberSetting FAILURES = new NumberSetting(FAILURES_KEY, 5, 1, 100);
    static final NumberSetting LOCK = new NumberSetting(LOCK_KEY, 15, 1, 1440);

    /** What the visitor's questions are, or how long the contact stays locked ({@code ids} empty then). */
    public record Found(List<Long> ids, Optional<Duration> locked) {
    }

    private final GuestInquiryMine mine;
    private final GuessLimiter guesses;
    private final CachedSetting<Integer> failures;
    private final CachedSetting<Integer> lock;

    public GuestInquiryFinder(GuestInquiryMine mine, SettingCache settings) {
        this.mine = mine;
        this.failures = settings.number(FAILURES);
        this.lock = settings.number(LOCK);
        this.guesses = new GuessLimiter(failures::get, () -> Duration.ofMinutes(lock.get()));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    /** What stops guessing an inquiry's password. */
    @Override
    public boolean superAdminOnly(String key) {
        return true;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                FAILURES.definition("상담 문의 \"보낸 문의\" 찾기에서 비밀번호를 몇 번 틀리면 그 연락처를 잠글지 (1~100회)",
                        "상담 문의 비밀번호 틀린 횟수는 1~100 사이의 정수로 입력하세요."),
                LOCK.definition("상담 문의 \"보낸 문의\" 찾기에서 연락처를 잠그는 시간(분, 1~1440). 하루 안에 다시 잠기면 두 배씩 늘어남",
                        "상담 문의 잠금 시간은 1~1440분 사이의 정수로 입력하세요."));
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        int minutes = lock.get();
        return List.of(AppliedLimit.feature(190, "상담 문의", "보낸 문의 찾기의 비밀번호 실패", "연락처마다",
                AppliedLimit.most(minutes + "분", failures.get(), "번"),
                minutes + "분 차단(다시 걸리면 두 배, 최대 24시간)", FAILURES_KEY));
    }

    public Found find(Board board, String contact, String password) {
        var asked = GuestContact.of(contact);
        if (asked.isEmpty() || password == null || password.isEmpty()) {
            return new Found(List.of(), Optional.empty());
        }
        var key = "guest-inquiry:" + board.getId() + ":" + asked.value();
        var locked = guesses.lockRemaining(key);
        if (locked.isPresent()) {
            return new Found(List.of(), locked);
        }
        var ids = mine.find(board, contact, password);
        if (ids.isEmpty()) {
            guesses.recordFailure(key);
            return new Found(List.of(), guesses.lockRemaining(key));
        }
        guesses.recordSuccess(key);
        return new Found(ids, Optional.empty());
    }
}
