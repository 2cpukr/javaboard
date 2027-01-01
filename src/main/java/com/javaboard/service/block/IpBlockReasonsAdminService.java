package com.javaboard.service.block;

import com.javaboard.service.settings.SettingChanges;
import com.javaboard.service.settings.SettingLines;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "차단 사유" on the IP block screen ({@link IpBlockReasons}): the whole list is saved at once, audited as {@code SITE_SETTING_UPDATE} with its key. */
@Service
public class IpBlockReasonsAdminService {

    private final IpBlockReasons reasons;
    private final SettingChanges changes;

    public IpBlockReasonsAdminService(IpBlockReasons reasons, SettingChanges changes) {
        this.reasons = reasons;
        this.changes = changes;
    }

    @Transactional
    public void update(String typed) {
        changes.saveIfChanged(IpBlockReasons.KEY, SettingLines.join(reasons.all()), IpBlockReasons.checked(typed));
    }
}
