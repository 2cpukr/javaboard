package com.javaboard.service.settings;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Every known setting, from all {@link SiteSettingDefinitions} beans. Keys must be unique. */
@Component
public class SiteSettingRegistry {

    private final Map<String, SiteSettingDefinition> definitions;
    private final Map<String, String> groups;
    private final Map<String, String> pages;
    private final Set<String> superAdminOnly;
    private final Set<String> inFile;
    private final Map<String, Integer> listedPlaces = new HashMap<>();

    public SiteSettingRegistry(List<SiteSettingDefinitions> owners) {
        this.definitions = owners.stream().flatMap(owner -> owner.siteSettings().stream())
                .collect(Collectors.toUnmodifiableMap(SiteSettingDefinition::key, Function.identity(), (first, second) -> {
                    throw new IllegalStateException("Site setting defined twice: " + first.key());
                }));
        this.groups = owners.stream().flatMap(owner -> owner.siteSettings().stream()
                        .map(definition -> Map.entry(definition.key(), owner.settingGroup(definition.key()))))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        this.pages = owners.stream().filter(owner -> owner.settingsPage() != null)
                .flatMap(owner -> owner.siteSettings().stream().map(definition -> Map.entry(definition.key(), owner.settingsPage())))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        this.superAdminOnly = owners.stream().flatMap(owner -> owner.siteSettings().stream()
                        .map(SiteSettingDefinition::key).filter(owner::superAdminOnly))
                .collect(Collectors.toUnmodifiableSet());
        this.inFile = owners.stream().flatMap(owner -> owner.siteSettings().stream()
                        .filter(definition -> !definition.isSecret() && owner.inFile(definition.key())))
                .map(SiteSettingDefinition::key).collect(Collectors.toUnmodifiableSet());
        owners.stream().flatMap(owner -> owner.startingOrder().stream()).forEach(key -> {
            if (!definitions.containsKey(key) || listedPlaces.putIfAbsent(key, listedPlaces.size()) != null) {
                throw new IllegalStateException("Starting order names an unknown setting or one twice: " + key);
            }
        });
    }

    /**
     * The order keys start in within their group: key order, or the order an owner
     * lists ({@link SiteSettingDefinitions#startingOrder}), keys it leaves out after it. In {@link SettingGroups#ELSEWHERE}
     * those of one feature stay together.
     */
    public Comparator<String> startingOrder() {
        return Comparator.<String>comparingInt(key -> SettingGroups.rank(groups.getOrDefault(key, "")))
                .thenComparingInt(key -> listedPlaces.getOrDefault(key, Integer.MAX_VALUE))
                .thenComparing(Comparator.naturalOrder());
    }

    /** The admin screen where a system setting is changed, when it has one ({@link SiteSettingDefinitions#settingsPage}). */
    public Optional<String> page(String key) {
        return Optional.ofNullable(pages.get(key));
    }

    /** Whether only super administrators see and change the setting ({@link SiteSettingDefinitions#superAdminOnly}). */
    public boolean superAdminOnly(String key) {
        return superAdminOnly.contains(key);
    }

    /** Whether the setting is in the downloaded settings file ({@link SiteSettingDefinitions#inFile}; never a secret). */
    public boolean inFile(String key) {
        return inFile.contains(key);
    }

    /** Whether the application defines the key (a system setting: its value may change, it is never deleted). */
    public boolean isSystem(String key) {
        return definitions.containsKey(key);
    }

    /** The group a system setting starts in. */
    public Optional<String> startingGroup(String key) {
        return Optional.ofNullable(groups.get(key)).map(SettingGroups::shown);
    }

    public Optional<SiteSettingDefinition> find(String key) {
        return Optional.ofNullable(definitions.get(key));
    }

    /** The values to pick from of a {@link SiteSettingDefinition#choice} setting; empty for any other. */
    public List<SiteSettingDefinition.Choice> choices(String key) {
        return find(key).map(SiteSettingDefinition::choices).orElse(List.of());
    }

    public Collection<SiteSettingDefinition> all() {
        return definitions.values();
    }
}
