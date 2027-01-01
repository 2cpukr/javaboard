package com.javaboard.service.editor;

import com.javaboard.dto.board.BoardRequest;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The largest picture the web editor takes, for the whole site: site setting {@value #KEY}, changed on the web editor
 * screen (user decision 2027-01-01) and apart from the limit of attached files ({@link AttachmentLimits}).
 */
@Component
public class EditorImageLimit implements SiteSettingDefinitions {

    public static final String KEY = "editor.image_max_mb";
    /** As high as one file of a request can be at all: spring.servlet.multipart.max-file-size. */
    public static final int TOP_MB = BoardRequest.MAX_FILE_MB;
    static final NumberSetting SIZE = new NumberSetting(KEY, 20, 1, TOP_MB);
    private static final long MEGABYTE = 1024L * 1024;
    /** What a request holds besides the picture itself. */
    private static final long AROUND_THE_PICTURE = 64 * 1024;

    private final CachedSetting<Integer> megabytes;
    private final AttachmentLimits limits;

    public EditorImageLimit(SettingCache settings, AttachmentLimits limits) {
        this.megabytes = settings.number(SIZE);
        this.limits = limits;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public String settingsPage() {
        return "/admin/editor";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SIZE.definition("웹편집기로 넣는 사진 하나의 최대 크기(MB, 1~100). 더 큰 사진은 저절로 줄여서 올립니다 (관리자 > 웹편집기 화면에서 수정)",
                "사진 하나의 최대 크기는 1~100 사이의 정수(MB)로 입력하세요."));
    }

    public int megabytes() {
        return megabytes.get();
    }

    /** The same in bytes, at most what one request may send: a larger picture is made smaller before it is sent. */
    public long maxBytes() {
        return Math.min(megabytes() * MEGABYTE, Math.max(1, limits.requestMaxBytes() - AROUND_THE_PICTURE));
    }
}
