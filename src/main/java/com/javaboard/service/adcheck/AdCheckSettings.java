package com.javaboard.service.adcheck;

import com.javaboard.service.ai.AiModelChoice;
import com.javaboard.service.ai.AiModels;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * How many posts and comments a day an AI is asked about at most ({@value #LIMIT_KEY}), and from which score (0 to 100) on a post is
 * reported and closed as secret (user decision 2026-12-30). Which boards are looked at is each board's
 * own setting (게시판 관리 "AI로 광고 글 찾기", off by default, user decision 2026-12-30); whether comments and photos are
 * looked at there too is said here for all of them (both off by default, user decision 2027-01-01).
 */
@Component
public class AdCheckSettings implements SiteSettingDefinitions {

    public static final String LIMIT_KEY = "ad_check.daily_limit";
    /** The admin screen where this is changed. */
    static final String PAGE = "/admin/ad-check";
    public static final String MODEL_KEY = "ad_check.model";
    public static final String REPORT_KEY = "ad_check.report_score";
    public static final String SECRET_KEY = "ad_check.secret_score";
    public static final String COMMENTS_KEY = "ad_check.comments";
    public static final String PHOTOS_KEY = "ad_check.photos";
    private static final SiteSettingDefinition COMMENTS = SiteSettingDefinition.bool(COMMENTS_KEY, false,
            "AI로 광고 글 찾기를 켠 게시판의 댓글도 봄 (true/false, 기본 false)");
    private static final SiteSettingDefinition PHOTOS = SiteSettingDefinition.bool(PHOTOS_KEY, false,
            "AI로 광고 글을 찾을 때 사진도 봄 (true/false, 기본 false. 글은 앞의 사진 3장, 댓글은 1장을 AI에 보내고 사진 속 개인정보는 가리지 못함)");
    private static final NumberSetting REPORT = new NumberSetting(REPORT_KEY, 80, 1, 100);
    private static final NumberSetting SECRET = new NumberSetting(SECRET_KEY, 90, 0, 100);
    private static final NumberSetting LIMIT = new NumberSetting(LIMIT_KEY, 500, 1, 100_000);

    private final AiModelChoice model;
    private final CachedSetting<Integer> limit;
    private final CachedSetting<Integer> report;
    private final CachedSetting<Integer> secret;
    private final CachedSetting<Boolean> comments;
    private final CachedSetting<Boolean> photos;

    public AdCheckSettings(SettingCache settings, AiModels models) {
        this.model = models.ofFeature(settings, MODEL_KEY, "AI 광고 글 찾기");
        this.limit = settings.number(LIMIT);
        this.report = settings.number(REPORT);
        this.secret = settings.number(SECRET);
        this.comments = settings.flag(COMMENTS);
        this.photos = settings.flag(PHOTOS);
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
        return List.of(model.definition(), COMMENTS, PHOTOS, LIMIT.definition("AI로 광고 글 찾기 하루 한도(개) (1~100000, 기본 500, 글과 댓글을 함께 셈. 넘으면 남겨 두었다가 나중에 봄. "
                + "볼 게시판은 게시판 관리에서 켬)", "AI 광고 글 찾기 하루 한도는 1~100000 사이의 정수로 입력하세요."),
                REPORT.definition("AI가 준 광고 점수(0~100)가 이 점수 이상이면 신고 관리에 올림 (1~100, 기본 80)",
                        "신고 관리에 올릴 점수는 1~100 사이의 정수로 입력하세요."),
                SECRET.definition("AI가 준 광고 점수가 이 점수 이상이면 신고 관리에 올리면서 비밀글(댓글은 비밀 댓글)로도 바꿈 (0~100, 기본 90, 0은 바꾸지 않음. "
                        + "글쓴이와 관리자만 보고, 관리자가 다시 공개할 때까지 글쓴이가 풀지 못함)",
                        "비밀글로 바꿀 점수는 0~100 사이의 정수로 입력하세요."));
    }

    /** Which AI model looks at the posts. */
    AiModelChoice model() {
        return model;
    }

    boolean comments() {
        return comments.get();
    }

    boolean photos() {
        return photos.get();
    }

    int reportScore() {
        return report.get();
    }

    /** 0: no post is closed. */
    int secretScore() {
        return secret.get();
    }

    boolean closes(int score) {
        return secretScore() > 0 && score >= secretScore();
    }

    /** What is closed is always reported, so that somebody looks at it. */
    boolean reports(int score) {
        return score >= reportScore() || closes(score);
    }

    int dailyLimit() {
        return limit.get();
    }
}
