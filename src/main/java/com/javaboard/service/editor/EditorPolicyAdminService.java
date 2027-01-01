package com.javaboard.service.editor;

import com.javaboard.dto.editor.EditorPhoneToolsRequest;
import com.javaboard.dto.editor.EditorPolicyRequest;
import com.javaboard.dto.editor.EditorPolicyView;
import com.javaboard.dto.editor.EditorPolicyView.Rule;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The web editor screen on the admin menu {@value #MENU}: which features are allowed (site setting
 * {@link EditorFeatures#KEY}) and which of them a phone shows first ({@link EditorFeatures#PHONE_KEY}), saved through
 * {@link SiteSettingService}, so audited as {@code SITE_SETTING_UPDATE}, and,
 * for administrators to see, what is always kept and what is always refused whatever they choose.
 */
@Service
public class EditorPolicyAdminService {

    public static final String MENU = "editor";

    static final List<Rule> ALWAYS_ALLOWED = List.of(
            new Rule("문단", "글자는 언제나 문단(<p>)으로 남습니다."),
            new Rule("줄바꿈", "문단 안의 줄바꿈(<br>)."),
            new Rule("목록 항목", "목록을 허용하면 그 항목(<li>)."));

    static final List<Rule> ALWAYS_FORBIDDEN = List.of(
            new Rule("스크립트·스타일", "<script>, <style>, <link>, <meta>는 저장하지도 보여 주지도 않습니다."),
            new Rule("이벤트 속성·style 속성", "onclick 같은 on* 속성과 style 속성은 만들지 않습니다(정렬·글자색은 정해진 클래스로만)."),
            new Rule("모르는 태그·속성", "서버가 아는 요소만 서버가 정한 속성으로 다시 씁니다. 브라우저가 보낸 HTML은 그대로 쓰지 않습니다."),
            new Rule("javascript:·data: 링크", "링크는 http:// 또는 https:// 주소만 받습니다."),
            new Rule("외부 이미지 주소", "이미지는 이 사이트에 올린 이미지(번호)만, 그 글에 붙은 것만 보입니다."),
            new Rule("다른 iframe·embed·object", "동영상은 유튜브와 틱톡의 영상 번호로만 받아 그 사이트의 플레이어(sandbox)로 보여 줍니다. 다른 사이트의 프레임은 CSP도 막습니다."),
            new Rule("문서·실행 파일 업로드", "편집기로는 PNG·JPEG·GIF·WebP 이미지(파일 내용으로 확인)만 올릴 수 있습니다. doc·pdf·zip 등은 거절합니다."));

    private final DocumentSchema schema;
    private final EditorFeatures features;
    private final EditorImageLimit imageLimit;
    private final SiteSettingService settings;

    public EditorPolicyAdminService(DocumentSchema schema, EditorFeatures features, EditorImageLimit imageLimit,
                                    SiteSettingService settings) {
        this.schema = schema;
        this.features = features;
        this.imageLimit = imageLimit;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public EditorPolicyView view() {
        return view(features.allowed(), features.phoneTools(), imageLimit.megabytes());
    }

    /** Saves the allowed features and the size of a picture when they changed; an unknown feature name or a size out of range is refused (400). */
    @Transactional
    public EditorPolicyView update(EditorPolicyRequest request) {
        var known = known("allowed", request.allowed());
        var wanted = new HashSet<>(request.allowed());
        var allowed = known.stream().filter(wanted::contains).toList();
        if (!Set.copyOf(allowed).equals(features.allowed())) {
            settings.updateSetting(new SiteSettingUpdateRequest(EditorFeatures.KEY, SettingLines.join(allowed)));
        }
        int size = imageLimit.megabytes();
        if (request.imageMaxMb() != null && request.imageMaxMb() != size) {
            size = request.imageMaxMb();
            settings.updateSetting("imageMaxMb", new SiteSettingUpdateRequest(EditorImageLimit.KEY, String.valueOf(size)));
        }
        return view(Set.copyOf(allowed), features.phoneTools().stream().filter(allowed::contains).toList(), size);
    }

    /** Saves which tools a phone shows first, in this order; an unknown feature name is refused (400). */
    @Transactional
    public EditorPolicyView updatePhoneTools(EditorPhoneToolsRequest request) {
        known("tools", request.tools());
        var tools = request.tools().stream().distinct().toList();
        if (!tools.equals(features.phoneTools())) {
            settings.updateSetting(new SiteSettingUpdateRequest(EditorFeatures.PHONE_KEY, SettingLines.join(tools)));
        }
        return view(features.allowed(), tools, imageLimit.megabytes());
    }

    /** Every feature's key; refuses keys that are not among them. */
    private List<String> known(String field, List<String> keys) {
        var known = schema.features().stream().map(EditorFeature::key).toList();
        if (!known.containsAll(keys)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, "웹편집기 기능 이름이 아닌 값이 있습니다.");
        }
        return known;
    }

    private EditorPolicyView view(Set<String> allowed, List<String> phoneTools, int imageMaxMb) {
        var rows = schema.features().stream().map(feature -> new EditorPolicyView.Feature(feature.key(),
                feature.label(), feature.description(), feature.output(), allowed.contains(feature.key()))).toList();
        return new EditorPolicyView(rows, phoneTools.stream().filter(allowed::contains).toList(), imageMaxMb,
                ALWAYS_ALLOWED, ALWAYS_FORBIDDEN);
    }
}
