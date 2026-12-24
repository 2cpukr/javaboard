package com.javaboard.service.board.comment;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/** How many comments (not counting their replies) a post page shows at once: site setting {@value #KEY}. */
@Component
public class CommentPageSize implements SiteSettingDefinitions {

    public static final String KEY = "comment.page_size";
    private static final NumberSetting SETTING = new NumberSetting(KEY, 50, 5, 500);

    private final CachedSetting<Integer> setting;

    public CommentPageSize(SettingCache settings) {
        this.setting = settings.number(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
                "글 화면에서 한 페이지에 보여 줄 댓글 수 (답글은 그 댓글과 함께, 5~500)",
                "한 페이지 댓글 수는 5~500 사이의 정수로 입력하세요."));
    }

    public int get() {
        return setting.get();
    }
}
