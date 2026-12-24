package com.javaboard.service.point.gift;

import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.level.LevelSettingUsage;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.stereotype.Component;

/** The lowest level that may give points, when the highest level is lowered below it. */
@Component
class GiftLevelUsage extends LevelSettingUsage {

    GiftLevelUsage(SiteSettingService settings, AuditRecorder auditRecorder, PointGiftSettings gifts) {
        super(settings, auditRecorder, PointGiftSettings.LEVEL_KEY, "포인트를 선물할 수 있는 레벨",
                () -> gifts.rules().minLevel());
    }
}
