package com.javaboard.service.member.idle;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.member.IdleMemberRepository;
import com.javaboard.service.member.MemberPurgeService;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Purges members who stopped coming (사용자 결정 2027-01-01): {@value #SILENT_KEY} months after the last visit when they never
 * wrote a post or a comment, {@value #WRITER_KEY} months when they did; 0 turns either off. A visit is a sign-in, or the
 * first page or app start of a day while signed in ({@code LastLoginService}). {@link #NOTICE} before that they are told by mail,
 * once ({@link IdleMemberNotices}), and every one of them waits that long after being told, also when the setting was just
 * turned on or made shorter. Coming back in time starts it all over. Once a day, each member in a transaction of their own.
 */
@Component
public class IdleMemberCleanup implements SiteSettingDefinitions {

    public static final String SILENT_KEY = "member.idle_months";
    public static final String WRITER_KEY = "member.idle_writer_months";
    public static final String DAILY_KEY = "member.idle_mail_daily";
    /** From being told to being purged. */
    public static final Duration NOTICE = Duration.ofDays(30);
    /** A notice this old was never acted on (the setting was off, or the server): the member is told again. */
    static final Duration STALE = NOTICE.multipliedBy(2);
    private static final int MIN_MONTHS = 3;
    private static final int MAX_MONTHS = 120;
    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(IdleMemberCleanup.class);
    private static final NumberSetting SILENT = new NumberSetting(SILENT_KEY, 12, 0, MAX_MONTHS);
    private static final NumberSetting WRITER = new NumberSetting(WRITER_KEY, 36, 0, MAX_MONTHS);
    private static final NumberSetting DAILY = new NumberSetting(DAILY_KEY, 50, 1, 10_000);

    private final IdleMemberRepository members;
    private final IdleMemberNotices notices;
    private final MemberPurgeService purges;
    private final List<IdleMemberKeeper> keepers;
    private final CachedSetting<Integer> silentMonths;
    private final CachedSetting<Integer> writerMonths;
    private final CachedSetting<Integer> dailyMails;

    public IdleMemberCleanup(IdleMemberRepository members, IdleMemberNotices notices, MemberPurgeService purges,
                             List<IdleMemberKeeper> keepers, SettingCache settings) {
        this.members = members;
        this.notices = notices;
        this.purges = purges;
        this.keepers = keepers;
        this.silentMonths = settings.number(SILENT);
        this.writerMonths = settings.number(WRITER);
        this.dailyMails = settings.number(DAILY);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    /** What is deleted does not come back. */
    @Override
    public boolean superAdminOnly(String key) {
        return true;
    }

    @Override
    public List<String> startingOrder() {
        return List.of(SILENT_KEY, WRITER_KEY, DAILY_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                months(SILENT, "글과 댓글을 하나도 쓰지 않은 회원이 이 개월 수 동안 한 번도 오지 않으면 탈퇴 처리하고 회원 정보를 완전 삭제(닉네임도 풀림). "
                        + "30일 전에 메일로 한 번 알리고, 그 사이 오면 처음부터 다시 셈. 0이면 안 함 (0 또는 3~120, 기본 12)"),
                months(WRITER, "글이나 댓글을 쓴 회원이 이 개월 수 동안 한 번도 오지 않으면 탈퇴 처리하고 회원 정보를 완전 삭제. 글과 댓글은 닉네임과 함께 남음. "
                        + "30일 전에 메일로 한 번 알림. 0이면 안 함 (0 또는 3~120, 기본 36)"),
                DAILY.definition("오래 안 온 회원에게 보내는 안내 메일의 하루 통수. 남은 회원은 다음 날 알림 (1~10000, 기본 50)",
                        "하루 안내 메일은 1~10000통 사이의 정수로 입력하세요."));
    }

    /** 0, or long enough that the notice does not come right after the last visit. */
    private static SiteSettingDefinition months(NumberSetting setting, String description) {
        return new SiteSettingDefinition(setting.key(), "NUMBER", String.valueOf(setting.defaultValue()), description,
                value -> SiteSettingDefinition.wholeNumber(value, 0, 0)
                        .or(() -> SiteSettingDefinition.wholeNumber(value, MIN_MONTHS, MAX_MONTHS)),
                "오래 안 온 회원 정리 기간은 0 또는 3~120개월로 입력하세요.");
    }

    /** What one run did. */
    public record Result(int told, int purged) {
    }

    /** Purges the members due now and tells the next ones. */
    @JobLabel("오래 안 온 회원 정리")
    @Scheduled(cron = "${javaboard.member.idle-cron:0 30 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public Result run() {
        int purged = purge(silentMonths.get(), false) + purge(writerMonths.get(), true);
        var mails = new int[] {dailyMails.get()};
        int told = tell(silentMonths.get(), false, mails) + tell(writerMonths.get(), true, mails);
        return new Result(told, purged);
    }

    private int purge(int months, boolean writers) {
        return idleSince(months).map(before -> {
            var now = Instant.now();
            return each("Purging", before,
                    afterId -> writers ? members.findDueWriters(before, now.minus(STALE), now.minus(NOTICE), afterId, Limit.of(BATCH))
                            : members.findDueSilent(before, now.minus(STALE), now.minus(NOTICE), afterId, Limit.of(BATCH)),
                    id -> purges.purgeIdle(id, before, now.minus(NOTICE), !writers), () -> true);
        }).orElse(0);
    }

    /** Tells those due in {@link #NOTICE}, as long as {@code mails} are left today. */
    private int tell(int months, boolean writers, int[] mails) {
        return idleSince(months).map(due -> {
            var before = due.plus(NOTICE);
            var stale = Instant.now().minus(STALE);
            return each("Telling", before,
                    afterId -> writers ? members.findUntoldWriters(before, stale, afterId, Limit.of(BATCH))
                            : members.findUntoldSilent(before, stale, afterId, Limit.of(BATCH)),
                    id -> {
                        if (notices.tell(id, before, writers)) {
                            mails[0]--;
                        }
                        return true;
                    }, () -> mails[0] > 0);
        }).orElse(0);
    }

    private static Optional<Instant> idleSince(int months) {
        return months <= 0 ? Optional.empty()
                : Optional.of(Instant.now().atOffset(ZoneOffset.UTC).minusMonths(months).toInstant());
    }

    private interface Page {
        List<Long> after(long id);
    }

    private interface Step {
        boolean done(Long id);
    }

    /** Goes through the members page by page, past the kept ones and those that fail (tried again on the next run). */
    private int each(String what, Instant lastVisitBefore, Page page, Step step,
                     BooleanSupplier more) {
        long afterId = 0;
        int count = 0;
        while (true) {
            var ids = page.after(afterId);
            var kept = new HashSet<Long>();
            if (!ids.isEmpty()) {
                keepers.forEach(keeper -> kept.addAll(keeper.kept(ids, lastVisitBefore)));
            }
            for (var id : ids) {
                if (!more.getAsBoolean()) {
                    return count;
                }
                try {
                    if (!kept.contains(id) && step.done(id)) {
                        count++;
                    }
                } catch (RuntimeException e) {
                    // Only the kind of failure: a database error's message can hold the member's email or nickname.
                    log.warn("{} idle member {} failed: {}", what, id, e.getClass().getName());
                }
            }
            if (ids.size() < BATCH) {
                return count;
            }
            afterId = ids.getLast();
        }
    }
}
