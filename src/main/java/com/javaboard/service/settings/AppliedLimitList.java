package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.domain.settings.SiteSettingGroup;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Every limit in force now ({@link AppliedLimits} beans) for the throttling screen, each with its settings group. */
@Service
public class AppliedLimitList {

    /**
     * A limit, its settings group ({@code null} when it is written in the code) and the settings tab that changes it
     * ({@code null} also when the signed-in administrator does not see the setting there).
     */
    public record Row(AppliedLimit limit, String group, String tab) {
    }

    /** The limits of one place, in order. */
    public record Place(String name, List<Row> rows) {
    }

    /** The limits whose excess is recorded, and the features' own ones. */
    public record View(List<Place> recorded, List<Place> features) {

        public int featureCount() {
            return features.stream().mapToInt(place -> place.rows().size()).sum();
        }
    }

    private final List<AppliedLimits> owners;
    private final SiteSettingRepository settings;
    private final SiteSettingGroupRepository groups;
    private final SettingLinks links;

    public AppliedLimitList(List<AppliedLimits> owners, SiteSettingRepository settings, SiteSettingGroupRepository groups,
                            SettingLinks links) {
        this.owners = owners;
        this.settings = settings;
        this.groups = groups;
        this.links = links;
    }

    /** Two queries, besides settings no longer cached. */
    @Transactional(readOnly = true)
    public View now() {
        var limits = owners.stream().flatMap(owner -> owner.appliedLimits().stream())
                .sorted(Comparator.comparingInt(AppliedLimit::order)).toList();
        var stored = settings.findAllById(limits.stream().map(AppliedLimit::settingKey).filter(Objects::nonNull)
                .distinct().toList()).stream().collect(Collectors.toMap(SiteSetting::getSettingKey, Function.identity()));
        var names = groups.findAll().stream().collect(Collectors.toMap(SiteSettingGroup::getId, SiteSettingGroup::getName));
        return new View(places(limits, true, stored, names), places(limits, false, stored, names));
    }

    private List<Place> places(List<AppliedLimit> limits, boolean recorded, Map<String, SiteSetting> stored,
                                      Map<Long, String> names) {
        var places = new LinkedHashMap<String, List<Row>>();
        limits.stream().filter(limit -> limit.recorded() == recorded).forEach(limit ->
                places.computeIfAbsent(limit.place(), name -> new ArrayList<>()).add(row(limit, stored, names)));
        return places.entrySet().stream().map(place -> new Place(place.getKey(), List.copyOf(place.getValue()))).toList();
    }

    private Row row(AppliedLimit limit, Map<String, SiteSetting> stored, Map<Long, String> names) {
        var setting = limit.settingKey() == null ? null : stored.get(limit.settingKey());
        if (setting == null) {
            return new Row(limit, null, null);
        }
        return new Row(limit, setting.getGroupId() == null ? "미분류" : names.get(setting.getGroupId()),
                links.opens(setting.getSettingKey()) ? SettingLinks.tabOf(setting) : null);
    }
}
