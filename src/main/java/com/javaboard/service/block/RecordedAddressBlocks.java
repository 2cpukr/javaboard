package com.javaboard.service.block;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.dto.block.IpBlockRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.menu.AdminMenuAccess;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * "차단" on a record screen that shows IP addresses masked: blocks the address of one row ({@link RecordedAddress})
 * without telling it, also when it is blocked already or must not be blocked ({@link ProtectedAddresses}).
 */
@Service
public class RecordedAddressBlocks {

    private final List<RecordedAddress> records;
    private final IpBlockAdminService blocks;
    private final ProtectedAddresses protectedAddresses;
    private final AdminMenuAccess menus;

    public RecordedAddressBlocks(List<RecordedAddress> records, IpBlockAdminService blocks,
                                 ProtectedAddresses protectedAddresses, AdminMenuAccess menus) {
        this.records = records;
        this.blocks = blocks;
        this.protectedAddresses = protectedAddresses;
        this.menus = menus;
    }

    /** Blocks the address of row {@code id} of the screen {@code menu} for good; 404 for no such row, 409 when blocked or never to be. */
    public void block(String menu, long id, String viewerAddress) {
        var record = records.stream().filter(each -> each.menu().equals(menu)).findFirst()
                .orElseThrow(RecordedAddressBlocks::notFound);
        menus.require(menu, AclPermission.READ);
        var address = record.address(id).orElseThrow(RecordedAddressBlocks::notFound);
        if (IpRange.parse(address).flatMap(protectedAddresses::within).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "차단하면 안 되는 IP로 지정되어 있어 차단하지 않았습니다.");
        }
        try {
            blocks.create(new IpBlockRequest(address, record.reason(id), null), viewerAddress);
        } catch (BusinessException e) {
            throw e.getStatus() == HttpStatus.CONFLICT
                    ? new BusinessException(HttpStatus.CONFLICT, "이미 차단한 IP입니다.") : e;
        }
    }

    private static BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다.");
    }
}
