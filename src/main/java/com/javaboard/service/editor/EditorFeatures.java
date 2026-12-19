package com.javaboard.service.editor;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.service.attachment.AttachmentNames;
import com.javaboard.service.editor.parts.EditorColor;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Which editor features are allowed now (site setting {@value #KEY}: the keys of {@link DocumentSchema#features()},
 * one per line; all of them at first). Everything else the editor or a browser might send is never kept or shown. The
 * administrators' screen is {@code /admin/editor}; saved by {@link EditorPolicyAdminService}.
 */
@Component
public class EditorFeatures implements SiteSettingDefinitions {

    public static final String KEY = "editor.features";

    private final DocumentSchema schema;
    private final CachedSetting<Set<String>> allowed;

    public EditorFeatures(DocumentSchema schema, SiteSettingRepository repository,
                          @Value("${javaboard.editor.cache-ttl:60s}") Duration cacheTtl) {
        this.schema = schema;
        this.allowed = new CachedSetting<>(repository, KEY, value -> parse(value).map(Set::copyOf), Set.copyOf(keys()),
                cacheTtl);
    }

    private List<String> keys() {
        return schema.features().stream().map(EditorFeature::key).toList();
    }

    /** The allowed keys of a typed list, in the schema's order; empty when a line is not a known feature. */
    Optional<List<String>> parse(String value) {
        var lines = SettingLines.parse(value, keys().size(), 50, line -> line).orElse(null);
        if (lines == null || !keys().containsAll(lines)) {
            return Optional.empty();
        }
        return Optional.of(keys().stream().filter(lines::contains).toList());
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
        return List.of(new SiteSettingDefinition(KEY, "STRING", String.join("\n", keys()),
                "웹편집기에서 허용하는 기능 (한 줄에 하나, 관리자 > 웹편집기 화면에서 수정)",
                value -> parse(value).map(SettingLines::join), "웹편집기 기능 이름이 아닌 줄이 있습니다."));
    }

    /** The feature keys allowed now. */
    @Transactional(readOnly = true)
    public Set<String> allowed() {
        return new LinkedHashSet<>(allowed.get());
    }

    /**
     * The editor of a form starting from {@code doc} (checked JSON), with the features allowed now and the colors,
     * uploading images to {@code uploadUrl} up to {@code imageMaxBytes}.
     */
    public EditorFormView form(String doc, String uploadUrl, long imageMaxBytes) {
        return new EditorFormView(true, doc, List.copyOf(allowed()),
                Arrays.stream(EditorColor.values()).map(color -> color.key() + ":" + color.label()).toList(),
                uploadUrl, imageMaxBytes, AttachmentNames.size(imageMaxBytes), false);
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            allowed.evict();
        }
    }
}
