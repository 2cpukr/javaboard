package com.javaboard.service.settings;

import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.exception.BusinessException;
import com.javaboard.exception.InvalidFieldsException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;

/**
 * The settings of a feature on the feature's own admin screen, in the rows of the settings screen
 * ({@code admin/setting-values :: cards}): those whose owner names the screen ({@link SiteSettingDefinitions#settingsPage}),
 * or the given ones. Names, titles and their order are the files' of {@link SettingNames}, so a setting, a site's own too, is
 * on its screen with no more than its owner and a line there. Saved through {@link SettingChanges}: each checked, audited by key.
 */
@Service
public class ScreenSettings {

    static final String UNKNOWN_KEY = "이 화면의 설정이 아닙니다.";

    private final SiteSettingRegistry registry;
    private final SettingNames names;
    private final SettingRows rows;
    private final StoredSettings stored;
    private final SettingChanges changes;
    private final SiteSettingService service;
    private final SettingScreenAccess access;

    public ScreenSettings(SiteSettingRegistry registry, SettingNames names, SettingRows rows, StoredSettings stored,
                          SettingChanges changes, SiteSettingService service, SettingScreenAccess access) {
        this.registry = registry;
        this.names = names;
        this.rows = rows;
        this.stored = stored;
        this.changes = changes;
        this.service = service;
        this.access = access;
    }

    /** The settings changed on the admin screen {@code page} that the signed-in administrator may see; one query. */
    @Transactional(readOnly = true)
    public List<SiteSettingRow.Card> cards(String page) {
        return cards(of(page).stream().filter(definition -> access.canSee(definition.key())).toList());
    }

    /** The same of one owner, for a screen that shows them in several places. */
    @Transactional(readOnly = true)
    public List<SiteSettingRow.Card> cards(SiteSettingDefinitions owner) {
        return cards(owner.siteSettings());
    }

    private List<SiteSettingRow.Card> cards(Collection<SiteSettingDefinition> definitions) {
        var values = stored.values(definitions.stream().map(SiteSettingDefinition::key).toList());
        return rows.cards(definitions.stream()
                .sorted(Comparator.comparing(SiteSettingDefinition::key, names.order().thenComparing(registry.startingOrder())))
                .map(definition -> shown(definition, values.getOrDefault(definition.key(), definition.defaultValue()))).toList());
    }

    /** A setting to change where it is shown, not on the settings screen; a secret goes out as the mask. */
    public static SiteSettingResponse shown(SiteSettingDefinition definition, String value) {
        return shown(definition, value, definition.valueType(), definition.description());
    }

    public static SiteSettingResponse shown(SiteSettingDefinition definition, String value, String valueType, String says) {
        var seen = !definition.isSecret() ? value : value.isEmpty() ? "" : SiteSettingDefinition.SECRET_MASK;
        return new SiteSettingResponse(definition.key(), seen, valueType, says, null, null, 0, null, definition.choices());
    }

    /** Saves the values of the screen {@code page} that changed, or none; a key of another screen is refused. */
    @Transactional
    public void save(String page, Map<String, String> values) {
        save(of(page), values, UNKNOWN_KEY, (key, value) -> value);
    }

    /**
     * The same of the given settings.
     *
     * @param unknown what a key that is none of them is refused with
     * @param toStore what is stored of a typed value, by key
     */
    @Transactional
    public void save(Collection<SiteSettingDefinition> definitions, Map<String, String> values, String unknown,
                     BinaryOperator<String> toStore) {
        for (var key : values.keySet()) {
            if (definitions.stream().noneMatch(definition -> definition.key().equals(key))) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, key, unknown);
            }
        }
        var now = stored.values(values.keySet());
        var refusals = new LinkedHashMap<String, List<String>>();
        for (var definition : definitions) {
            var key = definition.key();
            var typed = values.get(key);
            if (definition.isSecret() && (typed == null || typed.isBlank() || typed.equals(SiteSettingDefinition.SECRET_MASK))) {
                continue; // The screen only ever had the mask: what is stored stays.
            }
            var current = now.getOrDefault(key, definition.defaultValue());
            if (typed != null && !typed.strip().equals(current)) {
                access.requireChange(key);
                try {
                    changes.saveIfChanged(key, current, service.checked(definition, toStore.apply(key, typed.strip())));
                } catch (BusinessException refused) {
                    if (refused.getStatus() != HttpStatus.BAD_REQUEST) {
                        throw refused;
                    }
                    refusals.put(refused.getField() != null ? refused.getField() : key, List.of(refused.getMessage()));
                }
            }
        }
        if (!refusals.isEmpty()) {
            throw new InvalidFieldsException(refusals); // Nothing is saved: the screen marks every refused one.
        }
    }

    private List<SiteSettingDefinition> of(String page) {
        return registry.all().stream().filter(definition -> registry.page(definition.key()).filter(page::equals).isPresent()).toList();
    }
}
