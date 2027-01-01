package com.javaboard.service.attacklog;

import com.javaboard.dto.member.LogPersonal;
import com.javaboard.service.block.RecordedAddress;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Blocking an address of "공격 시도", by its row. */
@Component
public class AttackAddress implements RecordedAddress {

    private static final String REASON = "공격 시도";

    private final AttackLogQueryService attacks;

    public AttackAddress(AttackLogQueryService attacks) {
        this.attacks = attacks;
    }

    @Override
    public String menu() {
        return AttackLogQueryService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return attacks.personal(id).map(LogPersonal::ip);
    }

    @Override
    public String reason(long id) {
        return REASON;
    }

    @Override
    public List<String> reasons() {
        return List.of(REASON);
    }
}
