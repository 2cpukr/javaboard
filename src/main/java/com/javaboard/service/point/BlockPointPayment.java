package com.javaboard.service.point;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.message.BlockPayment;
import org.springframework.stereotype.Component;

/** Blocking paid for in points (point history "회원 차단"), in the caller's transaction. */
@Component
public class BlockPointPayment implements BlockPayment {

    private final PointSettings settings;
    private final PointLedger ledger;

    public BlockPointPayment(PointSettings settings, PointLedger ledger) {
        this.settings = settings;
        this.ledger = ledger;
    }

    @Override
    public boolean pointsOn() {
        return settings.enabled();
    }

    @Override
    public void charge(Long memberId, long points, Long blockedId) {
        ledger.apply(new PointChange(memberId, PointEntryType.USE, -points, PointReason.BLOCK,
                String.valueOf(blockedId), null, null, false, true));
    }
}
