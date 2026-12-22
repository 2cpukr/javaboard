package com.javaboard.initializer.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SiteSettingRegistry;
import com.javaboard.service.settings.SiteSettingPlacement;
import jakarta.persistence.EntityManager;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * Seeds every setting in {@link SiteSettingRegistry} that is missing (existing values are never changed) and places
 * it on the settings screen ({@link SiteSettingPlacement}).
 */
@Component
public class SiteSettingInitializer implements ApplicationRunner {

    private final SiteSettingRepository repository;
    private final SiteSettingRegistry registry;
    private final EntityManager entityManager;
    private final SiteSettingPlacement placement;

    public SiteSettingInitializer(SiteSettingRepository repository, SiteSettingRegistry registry,
                                  EntityManager entityManager, SiteSettingPlacement placement) {
        this.repository = repository;
        this.registry = registry;
        this.entityManager = entityManager;
        this.placement = placement;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean firstGrouping = placement.ungrouped();
        var seeded = new ArrayList<SiteSetting>();
        var existing = repository.findAllKeys();
        for (var definition : registry.all()) {
            if (!existing.contains(definition.key())) {
                // The key is assigned; persist explicitly so seeding never merges into an existing row.
                var setting = new SiteSetting(definition.key(), definition.defaultValue(), definition.valueType(),
                        definition.description());
                entityManager.persist(setting);
                seeded.add(setting);
            }
        }
        entityManager.flush();
        // The first start (or the first after V27) groups the system settings; later ones place only new settings.
        if (firstGrouping) {
            placement.groupSystemSettings();
        } else {
            seeded.sort(Comparator.comparing(SiteSetting::getSettingKey, registry.startingOrder()));
            seeded.forEach(placement::placeNewSystemSetting);
        }
    }
}
