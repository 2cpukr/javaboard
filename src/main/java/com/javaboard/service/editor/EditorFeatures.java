package com.javaboard.service.editor;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.service.attachment.AttachmentNames;
import com.javaboard.service.editor.parts.EditorColor;
import com.javaboard.service.editor.parts.ImageNode;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.settings.SettingCache;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Which editor features are allowed now (site setting {@value #KEY}: the keys of {@link DocumentSchema#features()},
 * one per line; all of them at first). Everything else the editor or a browser might send is never kept or shown. The
 * same class says which of them a phone shows first ({@value #PHONE_KEY}, in their order). The administrators' screen is
 * {@code /admin/editor}; saved by {@link EditorPolicyAdminService}.
 */
@Component
public class EditorFeatures implements SiteSettingDefinitions {

    public static final String KEY = "editor.features";

    public static final String PHONE_KEY = "editor.phone_tools";

    /** What fits in one row of a phone 360 pixels wide, beside undo and "더보기". */
    static final List<String> PHONE_DEFAULT = List.of("image", "bold", "link", "youtube", "bulletList");

    private final DocumentSchema schema;
    private final CachedSetting<Set<String>> allowed;
    private final CachedSetting<List<String>> phoneTools;

    public EditorFeatures(DocumentSchema schema, SettingCache cache) {
        this.schema = schema;
        this.allowed = cache.of(KEY, value -> parse(value).map(Set::copyOf), Set.copyOf(keys()));
        this.phoneTools = cache.of(PHONE_KEY, this::lines, PHONE_DEFAULT);
    }

    private List<String> keys() {
        return schema.features().stream().map(EditorFeature::key).toList();
    }

    /** The allowed keys of a typed list, in the schema's order; empty when a line is not a known feature. */
    Optional<List<String>> parse(String value) {
        return lines(value).map(lines -> keys().stream().filter(lines::contains).toList());
    }

    /** The keys of a typed list in its own order; empty when a line is not a known feature. */
    private Optional<List<String>> lines(String value) {
        return SettingLines.parse(value, keys().size(), 50, line -> line).filter(keys()::containsAll);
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
                value -> parse(value).map(SettingLines::join), "웹편집기 기능 이름이 아닌 줄이 있습니다."),
                new SiteSettingDefinition(PHONE_KEY, "STRING", String.join("\n", PHONE_DEFAULT),
                        "휴대폰의 편집기(모바일 웹과 앱)에 먼저 보일 단추 (한 줄에 하나, 보이는 순서대로, 관리자 > 웹편집기 화면에서 수정)",
                        value -> lines(value).map(SettingLines::join), "웹편집기 기능 이름이 아닌 줄이 있습니다."));
    }

    /** The feature keys allowed now. */
    @Transactional(readOnly = true)
    public Set<String> allowed() {
        return new LinkedHashSet<>(allowed.get());
    }

    /** The allowed features a phone shows first, in their order. */
    @Transactional(readOnly = true)
    public List<String> phoneTools() {
        var now = allowed.get();
        return phoneTools.get().stream().filter(now::contains).toList();
    }

    /**
     * The editor of a form starting from {@code doc} (checked JSON), with the features allowed now and the colors,
     * uploading images to {@code uploadUrl} up to {@code imageMaxBytes} and showing them there too.
     */
    public EditorFormView form(String doc, String uploadUrl, long imageMaxBytes) {
        return form(doc, uploadUrl, uploadUrl, imageMaxBytes);
    }

    /** An empty editor without pictures, for what administrators write that keeps none of its own. */
    public EditorFormView formWithoutImages(String page) {
        return formWith(key -> !ImageNode.TYPE.equals(key), RichDocuments.fromText(""), page);
    }

    /** An editor starting from {@code doc} with only these of the features allowed now (no pictures: nothing is uploaded). */
    public EditorFormView formWith(Predicate<String> tools, String doc, String page) {
        var form = form(doc, page, 0);
        return new EditorFormView(true, form.doc(), form.features().stream().filter(tools).toList(),
                form.phoneTools().stream().filter(tools).toList(), form.colors(), form.uploadUrl(), form.imageUrl(), 0, form.imageMaxSize(), false);
    }

    /** The editor of a form whose images are shown at another address ({@code imageUrl}) than they are uploaded to. */
    public EditorFormView form(String doc, String uploadUrl, String imageUrl, long imageMaxBytes) {
        return new EditorFormView(true, doc, List.copyOf(allowed()), phoneTools(),
                Arrays.stream(EditorColor.values()).map(color -> color.key() + ":" + color.label()).toList(),
                uploadUrl, imageUrl, imageMaxBytes, AttachmentNames.size(imageMaxBytes), false);
    }
}
