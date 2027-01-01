package com.javaboard.service.block;

import com.javaboard.domain.security.AccessBlock;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * "차단하면 안 되는 IP" on the IP block screen ({@link ProtectedAddresses}): the whole list is saved at once, audited as
 * {@code SITE_SETTING_UPDATE} with its key. An address that is blocked now is refused, since saving it would not open it.
 */
@Service
public class ProtectedAddressAdminService {

    private static final String FIELD = "addresses";

    private final ProtectedAddresses protectedAddresses;
    private final AccessBlockStore store;
    private final SettingChanges changes;

    public ProtectedAddressAdminService(ProtectedAddresses protectedAddresses, AccessBlockStore store, SettingChanges changes) {
        this.protectedAddresses = protectedAddresses;
        this.store = store;
        this.changes = changes;
    }

    /** Saves the list typed one per line: 400 for a line that is no address, 409 for one that is blocked now. */
    @Transactional
    public void update(String addresses) {
        var typed = ProtectedAddresses.parse(addresses)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, FIELD, ProtectedAddresses.INVALID));
        blockedNow(typed).ifPresent(block -> {
            throw new BusinessException(HttpStatus.CONFLICT, FIELD,
                    "지금 차단 중인 IP입니다: " + block.text() + ". 차단 목록에서 먼저 삭제하세요.");
        });
        changes.saveIfChanged(ProtectedAddresses.KEY, ProtectedAddresses.join(protectedAddresses.addresses()),
                ProtectedAddresses.join(typed));
    }

    private Optional<IpRange> blockedNow(List<ProtectedAddress> addresses) {
        var now = Instant.now();
        return store.list(IpBlockAdminService.KIND).stream().filter(block -> block.activeAt(now))
                .map(AccessBlock::getBlockValue).map(IpRange::parse).flatMap(Optional::stream)
                .filter(block -> addresses.stream().anyMatch(address -> block.overlaps(address.range()))).findFirst();
    }
}
