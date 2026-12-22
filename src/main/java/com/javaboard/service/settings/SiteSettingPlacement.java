package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.domain.settings.SiteSettingGroup;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.common.GroupedLayout;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Where settings sit on the settings screen: putting one at the end of a group, finding or making a group by name,
 * and the first grouping of the system settings by their owners' starting groups. Runs in the caller's transaction.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class SiteSettingPlacement {

    private final SiteSettingRepository settings;
    private final SiteSettingGroupRepository groups;
    private final SiteSettingRegistry registry;
    private final GroupedLayout<SiteSettingGroup, SiteSetting> layout;

    public SiteSettingPlacement(SiteSettingRepository settings, SiteSettingGroupRepository groups,
                                SiteSettingRegistry registry) {
        this.settings = settings;
        this.groups = groups;
        this.registry = registry;
        // Rows of keys no code declares any more are left out, like on the screen.
        this.layout = new GroupedLayout<>(groups, SiteSettingGroup::new, groupId -> settings.findInGroup(groupId).stream()
                .filter(setting -> registry.isSystem(setting.getSettingKey())).toList());
    }

    /** The settings screen's groups and their rules. */
    public GroupedLayout<SiteSettingGroup, SiteSetting> layout() {
        return layout;
    }

    /** Puts the setting last in the group ({@code null} = 미분류). */
    public void placeAtEnd(SiteSetting setting, Long groupId) {
        layout.placeAtEnd(setting, groupId);
    }

    /** The group with this name, made last when there is none. */
    public SiteSettingGroup group(String name) {
        return layout.groupNamed(name);
    }

    /** Whether nothing has been grouped yet (no group, no grouped setting): a new database or one from before V27. */
    public boolean ungrouped() {
        return groups.count() == 0 && !settings.existsByGroupIdIsNotNull();
    }

    /**
     * Groups every system setting by its starting group: the groups in {@link SettingGroups#ORDER} (a site's own after
     * them, by name), the settings in {@link SiteSettingRegistry#startingOrder}.
     */
    public void groupSystemSettings() {
        var system = settings.findAll().stream().filter(setting -> registry.isSystem(setting.getSettingKey()))
                .sorted(Comparator.comparing(SiteSetting::getSettingKey, registry.startingOrder())).toList();
        system.stream().map(setting -> registry.startingGroup(setting.getSettingKey()).orElseThrow()).distinct()
                .sorted(Comparator.comparingInt(SettingGroups::rank).thenComparing(Comparator.naturalOrder()))
                .forEach(this::group);
        for (var setting : system) {
            placeAtEnd(setting, group(registry.startingGroup(setting.getSettingKey()).orElseThrow()).getId());
        }
    }

    /**
     * Places a system setting seeded after the first grouping: in the group already holding the settings that start
     * in the same group (administrators may have renamed it), else the starting group by name (made when missing).
     */
    public void placeNewSystemSetting(SiteSetting setting) {
        var starting = registry.startingGroup(setting.getSettingKey()).orElseThrow();
        Long groupId = siblings(setting, starting).stream().map(SiteSetting::getGroupId).filter(Objects::nonNull)
                .findFirst().orElseGet(() -> group(starting).getId());
        placeAtEnd(setting, groupId);
    }

    private List<SiteSetting> siblings(SiteSetting setting, String starting) {
        return settings.findAll().stream().filter(other -> other != setting
                        && registry.startingGroup(other.getSettingKey()).filter(starting::equals).isPresent())
                .sorted(Comparator.comparing(SiteSetting::getSettingKey)).toList();
    }
}
