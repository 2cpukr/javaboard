package com.javaboard.service.answer;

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
 * How many answers a member may ask an AI for a day ({@value #MEMBER_KEY}) and how many all of them together
 * ({@value #SITE_KEY}). Shown on the admin screen AI 답 보기; which boards offer them: {@link AnswerBoards}.
 */
@Component
public class AnswerSettings implements SiteSettingDefinitions {

    public static final String MODEL_KEY = "ai_answer.model";
    public static final String MEMBER_KEY = "ai_answer.member_daily_limit";
    public static final String SITE_KEY = "ai_answer.daily_limit";
    private static final NumberSetting MEMBER = new NumberSetting(MEMBER_KEY, 5, 1, 1000);
    private static final NumberSetting SITE = new NumberSetting(SITE_KEY, 300, 1, 100_000);

    private final AiModelChoice model;
    private final CachedSetting<Integer> member;
    private final CachedSetting<Integer> site;

    public AnswerSettings(SettingCache settings, AiModels models) {
        this.model = models.ofFeature(settings, MODEL_KEY, "AI 답 보기");
        this.member = settings.number(MEMBER);
        this.site = settings.number(SITE);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.AI;
    }

    @Override
    public String settingsPage() {
        return AnswerAdminService.PAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(model.definition(), MEMBER.definition("AI 답 보기: 한 회원이 하루에 볼 수 있는 답(번) (1~1000, 기본 5. 관리자도 같음)", "한 회원의 하루 AI 답 수는 1~1000 사이의 정수로 입력하세요."),
                SITE.definition("AI 답 보기: 사이트 전체의 하루 한도(번) (1~100000, 기본 300, 넘으면 그날은 더 답하지 않음)",
                        "AI 답의 하루 한도는 1~100000 사이의 정수로 입력하세요."));
    }

    /** Which AI model answers. */
    AiModelChoice model() {
        return model;
    }

    int memberLimit() {
        return member.get();
    }

    int siteLimit() {
        return site.get();
    }
}
