package com.javaboard.service.block;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AccessBlock;
import com.javaboard.dto.block.IpBlockAdminView;
import com.javaboard.dto.block.IpBlockRequest;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * IP blocks on the admin menu {@value #MENU}: IPv4 addresses and ranges ({@link IpRange}) refused on the public site
 * by {@code IpBlockFilter}, except the ones that must stay open ({@link ProtectedAddresses}, 409). Stored, audited and refreshed in {@link BlockedAddresses} through {@link AccessBlockStore}.
 */
@Service
public class IpBlockAdminService {

    public static final String MENU = "ip-blocks";

    static final AccessBlockStore.Kind KIND = new AccessBlockStore.Kind(AccessBlock.TYPE_IP, "address",
            "IP 차단을 찾을 수 없습니다.", "이미 등록된 IP 대역입니다: ",
            AuditAction.IP_BLOCK_CREATE, AuditAction.IP_BLOCK_UPDATE, AuditAction.IP_BLOCK_DELETE);

    private final AccessBlockStore store;
    private final ProtectedAddresses protectedAddresses;

    public IpBlockAdminService(AccessBlockStore store, ProtectedAddresses protectedAddresses) {
        this.store = store;
        this.protectedAddresses = protectedAddresses;
    }

    /** Every IP block, newest first; {@code viewerAddress} marks the ones covering the administrator's own address. */
    @Transactional(readOnly = true)
    public List<IpBlockAdminView> findAll(String viewerAddress) {
        var now = Instant.now();
        return store.list(KIND).stream()
                .flatMap(block -> IpRange.parse(block.getBlockValue()).map(range -> toView(block, range, viewerAddress, now)).stream())
                .toList();
    }

    @Transactional
    public IpBlockAdminView create(IpBlockRequest request, String viewerAddress) {
        var range = range(request);
        var block = store.create(KIND, range.toString(), request.reason(), request.expiresOn());
        return toView(block, range, viewerAddress, Instant.now());
    }

    @Transactional
    public IpBlockAdminView update(Long id, IpBlockRequest request, String viewerAddress) {
        var range = range(request);
        var block = store.update(KIND, id, range.toString(), request.reason(), request.expiresOn());
        return toView(block, range, viewerAddress, Instant.now());
    }

    @Transactional
    public void delete(Long id) {
        store.delete(KIND, id);
    }

    /** What to block; refused when an address that must stay open is in it. */
    private IpRange range(IpBlockRequest request) {
        var range = IpRange.parse(request.address())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", IpRange.INVALID));
        protectedAddresses.within(range).ifPresent(open -> {
            throw new BusinessException(HttpStatus.CONFLICT, "address", "차단하면 안 되는 IP로 지정되어 있어 차단할 수 없습니다: "
                    + open.label() + ". 차단하려면 그 목록에서 먼저 빼세요.");
        });
        return range;
    }

    private IpBlockAdminView toView(AccessBlock block, IpRange range, String viewerAddress, Instant now) {
        return new IpBlockAdminView(block.getId(), range.toString(), range.first(), range.last(), range.size(),
                block.getReason(), store.expiresOn(block), block.activeAt(now), range.contains(viewerAddress),
                store.createdAt(block));
    }
}
