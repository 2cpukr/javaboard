package com.javaboard.service.attachment;

import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * The site's upload ceilings, site settings changed on the settings screen (사용자 요청 2026-12-21: .env 말고 관리자 설정):
 * {@value #FILE_KEY} (one file, MB, default 20, at most the boards' own top {@link BoardRequest#MAX_FILE_MB}) above any
 * board's setting, and {@value #REQUEST_KEY} (everything one request sends, MB, default 100). {@code UploadSizeFilter}
 * refuses a request over them before any page; the multipart settings in application.yml are only the fixed outer
 * tops ({@value #TOP_REQUEST_MB} MB). A proxy in front (nginx {@code client_max_body_size}) needs its own change.
 */
@Component
public class AttachmentLimits implements SiteSettingDefinitions {

    public static final String FILE_KEY = "attachment.max_file_mb";
    public static final String REQUEST_KEY = "attachment.max_request_mb";
    /** The highest request ceiling an administrator can set: spring.servlet.multipart.max-request-size. */
    public static final int TOP_REQUEST_MB = 2048;
    static final NumberSetting FILE = new NumberSetting(FILE_KEY, 20, 1, BoardRequest.MAX_FILE_MB);
    static final NumberSetting REQUEST = new NumberSetting(REQUEST_KEY, 100, 1, TOP_REQUEST_MB);
    private static final long MEGABYTE = 1024L * 1024;

    private final CachedSetting<Integer> fileMb;
    private final CachedSetting<Integer> requestMb;

    public AttachmentLimits(SettingCache settings,
                            @Value("${javaboard.attachment.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.fileMb = settings.number(FILE, settingsCacheTtl);
        this.requestMb = settings.number(REQUEST, settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ATTACHMENT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                FILE.definition("파일 1개의 서버 한도(MB): 게시판마다 정한 첨부·편집기 이미지 크기도 이보다 크게 올릴 수 없습니다 (1~100)",
                        "파일 1개의 서버 한도는 1~100 사이의 정수(MB)로 입력하세요."),
                REQUEST.definition("한 번에 올리는 전체 크기 한도(MB): 글 하나에 여러 파일을 함께 올릴 때 모두 합친 크기. "
                        + "nginx를 쓰면 client_max_body_size도 이 값 이상으로 바꿔야 합니다 (1~2048)",
                        "한 번에 올리는 전체 크기 한도는 1~2048 사이의 정수(MB)로 입력하세요."));
    }

    /** The largest file a board accepts now: its own limit, at most the server's. */
    public long maxBytes(BoardAttachments rules) {
        return Math.min(rules.maxBytes(), serverMaxBytes());
    }

    /** One file's ceiling for the whole site. */
    public long serverMaxBytes() {
        return fileMb.get() * MEGABYTE;
    }

    /** Everything one request may send. */
    public long requestMaxBytes() {
        return requestMb.get() * MEGABYTE;
    }

    /** The refusal of a file over {@link #serverMaxBytes()}, in plain words. */
    public String fileTooLarge() {
        return "파일이 너무 큽니다. 파일 1개는 " + AttachmentNames.size(serverMaxBytes()) + "까지 올릴 수 있습니다.";
    }

    /** The refusal of a request over {@link #requestMaxBytes()}. */
    public String requestTooLarge() {
        return "한 번에 올리는 파일이 너무 큽니다. 모두 합쳐 " + AttachmentNames.size(requestMaxBytes()) + "까지 올릴 수 있습니다.";
    }
}
