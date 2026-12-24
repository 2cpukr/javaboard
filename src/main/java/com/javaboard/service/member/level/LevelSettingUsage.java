package com.javaboard.service.member.level;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.SiteSettingService;

import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/** A site setting that holds the lowest member level allowed to do something; a feature with one extends this as a bean. */
public abstract class LevelSettingUsage implements MemberLevelUsage {

    private static final String MENU = "settings";

    private final SiteSettingService settings;
    private final AuditRecorder auditRecorder;
    private final String key;
    private final String label;
    private final IntSupplier level;

    protected LevelSettingUsage(SiteSettingService settings, AuditRecorder auditRecorder, String key, String label,
                                IntSupplier level) {
        this.settings = settings;
        this.auditRecorder = auditRecorder;
        this.key = key;
        this.label = label;
        this.level = level;
    }

    @Override
    public List<Use> above(int highest) {
        int now = level.getAsInt();
        return now <= highest ? List.of() : List.of(new Use("setting:" + key, MENU, "설정: " + label, null, now, 0));
    }

    @Override
    public List<Moved> move(List<Use> uses, Map<String, Integer> levels) {
        uses.forEach(use -> store(levels.get(use.key())));
        return uses.stream().map(use -> use.movedTo(levels.get(use.key()), null)).toList();
    }

    @Override
    public List<Moved> undoable(List<Moved> moved) {
        return moved.stream().filter(one -> one.key().equals("setting:" + key) && one.to() == level.getAsInt()).toList();
    }

    @Override
    public void undo(List<Moved> moved) {
        moved.forEach(one -> store(one.from()));
    }

    private void store(int to) {
        settings.storeValue(key, String.valueOf(to));
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_UPDATE, key);
    }
}
