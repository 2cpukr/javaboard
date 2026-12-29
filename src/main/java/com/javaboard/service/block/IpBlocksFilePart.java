package com.javaboard.service.block;

import jakarta.validation.Validator;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * The IP blocks in the settings file: left out of a download at first, as they hold members' addresses and why they were
 * blocked. One that would shut out the uploading administrator or an address that must stay open is not added.
 */
@Component
@Order(40)
class IpBlocksFilePart extends AccessBlockFilePart {

    private final ProtectedAddresses protectedAddresses;

    IpBlocksFilePart(AccessBlockStore store, ProtectedAddresses protectedAddresses, Validator validator) {
        super(store, IpBlockAdminService.KIND, "IP 차단", validator);
        this.protectedAddresses = protectedAddresses;
    }

    @Override
    public String key() {
        return "ipBlocks";
    }

    @Override
    public String note() {
        return super.note() + ". 회원의 IP와 차단 이유가 들어 있어 처음에는 빼 둡니다.";
    }

    @Override
    public boolean checked() {
        return false;
    }

    @Override
    Optional<Checked> check(String value, Upload upload) {
        return IpRange.parse(value).map(range -> new Checked(range.toString(), range.text(), refusal(range, upload)));
    }

    private String refusal(IpRange range, Upload upload) {
        if (range.contains(upload.address())) {
            return "지금 접속한 내 IP(" + upload.address() + ")가 들어 있습니다.";
        }
        return protectedAddresses.within(range)
                .map(open -> "차단하면 안 되는 IP(" + open.text() + ")가 들어 있습니다.").orElse(null);
    }

    @Override
    String invalid() {
        return IpRange.INVALID;
    }

    @Override
    String unit() {
        return "IP";
    }
}
