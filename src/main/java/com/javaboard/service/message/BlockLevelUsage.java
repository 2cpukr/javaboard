package com.javaboard.service.message;

import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.level.LevelSettingUsage;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.stereotype.Component;

/** The lowest level that may block other members, when the highest level is lowered below it. */
@Component
class BlockLevelUsage extends LevelSettingUsage {

    BlockLevelUsage(SiteSettingService settings, AuditRecorder auditRecorder, BlockRules rules) {
        super(settings, auditRecorder, BlockRules.MIN_LEVEL_KEY, "회원을 차단할 수 있는 레벨", rules::minLevel);
    }
}
