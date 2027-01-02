package com.javaboard.service.linksummary;

import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiModelChoice;
import com.javaboard.service.ai.AiModels;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.HostList;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingChangeWarning;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Whether links in posts are summarised by an AI ({@value #ENABLED_KEY}, off by default, user decision 2026-12-29), how
 * many a day at most ({@value #LIMIT_KEY}) and the sites left out ({@value #EXCLUDED_KEY}). It costs money and sends
 * pages to an outside service, so only super administrators change it.
 */
@Component
public class LinkSummarySettings implements SiteSettingDefinitions, SiteSettingChangeWarning {

    public static final String ENABLED_KEY = "link_summary.enabled";
    public static final String MODEL_KEY = "link_summary.model";
    public static final String DETAIL_KEY = "link_summary.detail_enabled";
    public static final String LIMIT_KEY = "link_summary.daily_limit";
    public static final String EXCLUDED_KEY = "link_summary.excluded_hosts";
    public static final String RETRY_KEY = "link_summary.retry_times";
    /** The admin screen where these are changed. */
    static final String PAGE = "/admin/link-summary";
    static final String NO_KEY = "서버 .env에 고른 AI의 키가 없어서 켜도 요약하지 않습니다. 키를 넣고 다시 시작하세요.";
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, false,
            "링크 AI 요약 (한 줄에 링크만 있으면 주소 아래에 출처와 제목을 보여 주고 짧은 요약은 펼쳐서 봄. 켠 뒤에 올리거나 고친 글부터, "
                    + "회원 전용 게시판과 비밀글도 요약하되 그 글을 읽을 수 있는 사람에게만 보임. 링크가 가리키는 페이지의 글을 바깥 AI로 보냄)");
    private static final SiteSettingDefinition DETAIL = SiteSettingDefinition.bool(DETAIL_KEY, true,
            "해외 링크는 요약을 펼치면 한국어로 더 자세히 (링크 AI 요약을 켰을 때만. 누가 처음 펼 때 한 번만 만들어 함께 씀)");
    private static final NumberSetting LIMIT = new NumberSetting(LIMIT_KEY, 300, 1, 100_000);

    /** Sites with two names: either one in the list leaves out both. */
    private static final List<List<String>> TWO_NAMES = List.of(List.of("x.com", "twitter.com"), List.of("threads.com", "threads.net"));

    private final AiChat ai;
    private final AiModelChoice model;
    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Boolean> detail;
    private final CachedSetting<Integer> limit;
    private final CachedSetting<List<String>> excluded;
    private final CachedSetting<RetryTimes> retryTimes;

    public LinkSummarySettings(SettingCache settings, AiModels models, AiChat ai) {
        this.ai = ai;
        this.model = models.ofFeature(settings, MODEL_KEY, "AI 링크 요약");
        this.enabled = settings.flag(ENABLED);
        this.detail = settings.flag(DETAIL);
        this.limit = settings.number(LIMIT);
        this.excluded = settings.of(EXCLUDED_KEY, HostList::parse, List.of());
        this.retryTimes = settings.of(RETRY_KEY, RetryTimes::parse, RetryTimes.parse(RetryTimes.FIRST).orElseThrow());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.AI;
    }

    @Override
    public String settingsPage() {
        return PAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(ENABLED, model.definition(), DETAIL,
                LIMIT.definition("링크 AI 요약 하루 한도(개) (1~100000, 기본 300, 요약과 자세히 보기를 함께 셈. 넘으면 그날은 주소만 보임)",
                        "링크 AI 요약 하루 한도는 1~100000 사이의 정수로 입력하세요."),
                new SiteSettingDefinition(EXCLUDED_KEY, "STRING", "",
                        "링크를 요약하지 않을 사이트 (한 줄에 하나, 예: example.com, 하위 도메인 포함. 이미 만든 요약도 바로 안 보임)",
                        value -> HostList.parse(value).map(SettingLines::join),
                        "요약하지 않을 사이트는 한 줄에 하나씩 example.com처럼 주소(호스트)만 " + HostList.MAX_HOSTS + "개까지 입력하세요."),
                new SiteSettingDefinition(RETRY_KEY, "STRING", RetryTimes.FIRST,
                        "링크의 사이트가 답하지 않을 때 다시 읽는 때 (처음 읽은 때부터, 기본 " + RetryTimes.FIRST + ". 비우면 다시 읽지 않음)",
                        value -> RetryTimes.parse(value).map(RetryTimes::toString),
                        "다시 읽는 때는 10분, 1시간처럼 짧은 것부터 쉼표로 나눠 " + RetryTimes.MAX_TIMES + "개까지, 7일(168시간) 안으로 입력하세요."));
    }

    @Override
    public Optional<String> warning(String key, String value) {
        return ENABLED_KEY.equals(key) && "true".equals(value) && !ai.configured(model) ? Optional.of(NO_KEY) : Optional.empty();
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** Which AI model writes the summaries. */
    AiModelChoice model() {
        return model;
    }

    /** Whether a link to a page in another language opens for more in Korean. */
    boolean detail() {
        return detail.get();
    }

    /** The sites left out, one a line. */
    String excludedLines() {
        return SettingLines.join(excluded.get());
    }

    /** Sites whose links get no summary: those left out, and those that only say whose post it is ({@link PostSite}). */
    List<String> withoutSummary() {
        return Stream.concat(excluded.get().stream(), TWO_NAMES.stream().flatMap(List::stream)).distinct().toList();
    }

    int dailyLimit() {
        return limit.get();
    }

    RetryTimes retryTimes() {
        return retryTimes.get();
    }

    boolean excludes(String host) {
        var sites = excluded.get();
        return HostList.covers(sites, host) || TWO_NAMES.stream().anyMatch(names -> HostList.covers(names, host)
                && names.stream().anyMatch(name -> HostList.covers(sites, name)));
    }
}
