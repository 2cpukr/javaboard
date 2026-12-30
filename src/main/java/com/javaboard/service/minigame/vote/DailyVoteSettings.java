package com.javaboard.service.minigame.vote;

import com.javaboard.service.minigame.MiniGameSettings;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The daily vote's settings (admin menu 미니 게임): on/off (off by default), for how many days a vote hangs, the points for voting, for the member whose
 * candidate is hung (more with their photo), for the first who recommended it and for the others who did, how many recommends a candidate needs, how many a member may
 * give a day, how many reports close a candidate, for how many days
 * a report counts, and what it costs.
 */
@Component
public class DailyVoteSettings implements MiniGameSettings {

    public static final String ENABLED_KEY = "minigame.vote.enabled";
    public static final String DAYS_KEY = "minigame.vote.days";
    public static final String VOTE_POINTS_KEY = "minigame.vote.vote_points";
    public static final String PICK_POINTS_KEY = "minigame.vote.pick_points";
    public static final String PHOTO_POINTS_KEY = "minigame.vote.photo_points";
    public static final String RECOMMEND_POINTS_KEY = "minigame.vote.recommend_points";
    public static final String RECOMMENDERS_KEY = "minigame.vote.recommenders";
    public static final String OTHERS_POINTS_KEY = "minigame.vote.others_points";
    public static final String MIN_RECOMMENDS_KEY = "minigame.vote.min_recommends";
    public static final String DAILY_RECOMMENDS_KEY = "minigame.vote.daily_recommends";
    public static final String REPORTS_KEY = "minigame.vote.reports";
    public static final String REPORT_DAYS_KEY = "minigame.vote.report_days";
    public static final String REPORT_POINTS_KEY = "minigame.vote.report_points";

    private static final int MAX_POINTS = 100_000;
    static final int MAX_COUNT = 100;
    private static final int MAX_DAYS = 30;
    /** Every candidate may wait at least this long. */
    private static final int MAX_REPORT_DAYS = DailyVotePicker.WAITING_LEAST_DAYS;

    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, false, "A vs B 사용");
    private static final NumberSetting DAYS = new NumberSetting(DAYS_KEY, 7, 1, MAX_DAYS);
    private static final NumberSetting VOTE_POINTS = new NumberSetting(VOTE_POINTS_KEY, 2, 0, MAX_POINTS);
    private static final NumberSetting PICK_POINTS = new NumberSetting(PICK_POINTS_KEY, 100, 0, MAX_POINTS);
    private static final NumberSetting PHOTO_POINTS = new NumberSetting(PHOTO_POINTS_KEY, 150, 0, MAX_POINTS);
    private static final NumberSetting RECOMMEND_POINTS = new NumberSetting(RECOMMEND_POINTS_KEY, 10, 0, MAX_POINTS);
    private static final NumberSetting RECOMMENDERS = new NumberSetting(RECOMMENDERS_KEY, 5, 0, MAX_COUNT);
    private static final NumberSetting OTHERS_POINTS = new NumberSetting(OTHERS_POINTS_KEY, 2, 0, MAX_POINTS);
    private static final NumberSetting MIN_RECOMMENDS = new NumberSetting(MIN_RECOMMENDS_KEY, 10, 1, MAX_COUNT);
    private static final NumberSetting DAILY_RECOMMENDS = new NumberSetting(DAILY_RECOMMENDS_KEY, 1, 1, MAX_COUNT);
    private static final NumberSetting REPORTS = new NumberSetting(REPORTS_KEY, 10, 1, MAX_COUNT);
    private static final NumberSetting REPORT_DAYS = new NumberSetting(REPORT_DAYS_KEY, 7, 1, MAX_REPORT_DAYS);
    private static final NumberSetting REPORT_POINTS = new NumberSetting(REPORT_POINTS_KEY, 100, 0, MAX_POINTS);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> days;
    private final CachedSetting<Integer> votePoints;
    private final CachedSetting<Integer> pickPoints;
    private final CachedSetting<Integer> photoPoints;
    private final CachedSetting<Integer> recommendPoints;
    private final CachedSetting<Integer> recommenders;
    private final CachedSetting<Integer> othersPoints;
    private final CachedSetting<Integer> minRecommends;
    private final CachedSetting<Integer> dailyRecommends;
    private final CachedSetting<Integer> reports;
    private final CachedSetting<Integer> reportDays;
    private final CachedSetting<Integer> reportPoints;

    public DailyVoteSettings(SettingCache cache) {
        this.enabled = cache.flag(ENABLED);
        this.days = cache.number(DAYS);
        this.votePoints = cache.number(VOTE_POINTS);
        this.pickPoints = cache.number(PICK_POINTS);
        this.photoPoints = cache.number(PHOTO_POINTS);
        this.recommendPoints = cache.number(RECOMMEND_POINTS);
        this.recommenders = cache.number(RECOMMENDERS);
        this.othersPoints = cache.number(OTHERS_POINTS);
        this.minRecommends = cache.number(MIN_RECOMMENDS);
        this.dailyRecommends = cache.number(DAILY_RECOMMENDS);
        this.reports = cache.number(REPORTS);
        this.reportDays = cache.number(REPORT_DAYS);
        this.reportPoints = cache.number(REPORT_POINTS);
    }

    @Override
    public String gameKey() {
        return DailyVoteGame.KEY;
    }

    @Override
    public String gameLabel() {
        return DailyVoteGame.NAME;
    }

    @Override
    public String gameDescription() {
        return "둘 중 하나를 고르는 투표입니다. 회원이 올린 vs 가운데 추천이 가장 많은 것이 교체 기간마다 밤 12시에 저절로 걸리고, "
                + "올린 vs가 없으면 미리 넣어 둔 질문이 걸립니다.";
    }

    @Override
    public String gamePage() {
        return DailyVoteGame.PATH;
    }

    @Override
    public String adminPart() {
        return "admin/minigame-vote-questions";
    }

    @Override
    public int gameOrder() {
        return 5;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                DAYS.definition("A vs B 교체 기간 (일, 이 기간마다 밤 12시에 다음 vs로 바뀜, 줄이면 걸려 있는 것이 바로 바뀔 수 있음)", invalid(1, MAX_DAYS)),
                VOTE_POINTS.definition("A vs B 투표한 회원이 받는 포인트 (0이면 없음)", invalid(0, MAX_POINTS)),
                PICK_POINTS.definition("A vs B 올린 vs가 걸린 회원이 받는 포인트 (0이면 없음)", invalid(0, MAX_POINTS)),
                PHOTO_POINTS.definition("A vs B 사진까지 올린 vs가 걸린 회원이 받는 포인트 (글 포인트까지 합친 것, 관리자가 넣은 사진은 글만 올린 것과 같음)", invalid(0, MAX_POINTS)),
                RECOMMEND_POINTS.definition("A vs B 걸린 vs를 먼저 추천한 회원이 받는 포인트 (0이면 없음)", invalid(0, MAX_POINTS)),
                RECOMMENDERS.definition("A vs B 추천 포인트를 받는 회원 수 (먼저 추천한 순서)", invalid(0, MAX_COUNT)),
                OTHERS_POINTS.definition("A vs B 걸린 vs를 추천한 나머지 회원이 받는 포인트 (0이면 없음)", invalid(0, MAX_POINTS)),
                MIN_RECOMMENDS.definition("A vs B 올린 vs가 걸리는 데 필요한 추천 수", invalid(1, MAX_COUNT)),
                DAILY_RECOMMENDS.definition("A vs B 하루 추천 수 (회원마다)", invalid(1, MAX_COUNT)),
                REPORTS.definition("A vs B 올린 vs를 저절로 비밀로 닫는 신고 수 (신고 기한 안에 이만큼 모이면 닫힘)", invalid(1, MAX_COUNT)),
                REPORT_DAYS.definition("A vs B 신고 기한 (일, 지난 신고는 세지 않고 낸 포인트도 돌려주지 않음)", invalid(1, MAX_REPORT_DAYS)),
                REPORT_POINTS.definition("A vs B 신고 한 번에 내는 포인트 (기한 안에 vs가 삭제되면 돌려줌, 0이면 없음)", invalid(0, MAX_POINTS)));
    }

    private static String invalid(int min, int max) {
        return min + "~" + max + " 사이의 정수여야 합니다.";
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** For how many days a vote hangs. */
    public int days() {
        return days.get();
    }

    public int votePoints() {
        return votePoints.get();
    }

    public int pickPoints() {
        return pickPoints.get();
    }

    /** With their own photo, all together. */
    public int photoPoints() {
        return photoPoints.get();
    }

    public int recommendPoints() {
        return recommendPoints.get();
    }

    public int recommenders() {
        return recommenders.get();
    }

    /** What each who recommended it after the first ones gets. */
    public int othersPoints() {
        return othersPoints.get();
    }

    public int minRecommends() {
        return minRecommends.get();
    }

    public int dailyRecommends() {
        return dailyRecommends.get();
    }

    public int reports() {
        return reports.get();
    }

    public int reportDays() {
        return reportDays.get();
    }

    public int reportPoints() {
        return reportPoints.get();
    }
}
