package com.javaboard.service.board;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.acl.MemberAclService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which boards a site-wide notice (전체 공지) reaches by who set it: every board for a top administrator
 * ({@code SUPER_ADMIN}); otherwise only the boards the setter manages by the member ACL (MANAGE on the board or its
 * group, given to their member account) — an administrator's site-wide notice stays on the boards they look after.
 */
@Component
public class WideNoticeReach {

    private final AdminUserRepository adminUsers;
    private final MemberAclService acl;
    private final BoardDirectory directory;

    public WideNoticeReach(AdminUserRepository adminUsers, MemberAclService acl, BoardDirectory directory) {
        this.adminUsers = adminUsers;
        this.acl = acl;
        this.directory = directory;
    }

    /** The boards the setter's site-wide notices may reach; {@code null} for every board. */
    @Transactional(readOnly = true)
    public Set<Long> of(Long setterId) {
        if (setterId == null) {
            return Set.of();
        }
        var top = adminUsers.findByUser_Id(setterId).filter(admin -> admin.getAdminRole() == AdminRole.SUPER_ADMIN);
        if (top.isPresent()) {
            return null;
        }
        var keys = directory.all().stream().map(board -> String.valueOf(board.id())).toList();
        return acl.allowedKeysOfMember(setterId, BoardAcl.BOARD, keys, AclPermission.MANAGE).stream()
                .map(Long::valueOf).collect(Collectors.toUnmodifiableSet());
    }
}
