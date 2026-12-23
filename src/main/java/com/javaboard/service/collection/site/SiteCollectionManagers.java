package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.admin.AdminUserAppointRequest;
import com.javaboard.dto.collection.SiteCollectionManagerView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.admin.AdminPermissionService;
import com.javaboard.service.admin.AdminUserService;
import com.javaboard.service.admin.AdministratorRemovedEvent;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Who looks after each site collection: one manager each, and nobody two. A member given one becomes an appointed
 * administrator with the "내 모음" menu alone; an administrator gets that menu beside those they have. Taking it back takes
 * the menu, and an appointee left with no menu is a plain member again.
 */
@Service
public class SiteCollectionManagers {

    private final SiteCollectionRepository collections;
    private final MemberLookup members;
    private final MemberDisplayNames names;
    private final AdminAccounts admins;
    private final AdminUserService adminUsers;
    private final AdminPermissionService permissions;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder audit;

    public SiteCollectionManagers(SiteCollectionRepository collections, MemberLookup members, MemberDisplayNames names,
                                  AdminAccounts admins, AdminUserService adminUsers, AdminPermissionService permissions,
                                  CurrentAdmin currentAdmin, AuditRecorder audit) {
        this.collections = collections;
        this.members = members;
        this.names = names;
        this.admins = admins;
        this.adminUsers = adminUsers;
        this.permissions = permissions;
        this.currentAdmin = currentAdmin;
        this.audit = audit;
    }

    /** The active accounts with exactly this nickname or username. */
    @Transactional(readOnly = true)
    public List<SiteCollectionManagerView> find(String text) {
        currentAdmin.requireSuperAdmin();
        var asked = text == null ? "" : text.strip();
        if (asked.isEmpty()) {
            return List.of();
        }
        return Stream.concat(members.activeByNickname(List.of(asked)).values().stream(),
                members.activeByUsername(asked).stream()).distinct().map(this::view).toList();
    }

    private SiteCollectionManagerView view(User user) {
        var held = collections.findByManagerId(user.getId());
        var note = held.map(site -> "이미 \"" + site.getTitle() + "\"을(를) 맡고 있습니다.")
                .orElseGet(() -> administrator(user).isPresent()
                        ? "관리자 · 정하면 지금 권한에 \"내 모음\" 메뉴가 더해집니다."
                        : "회원 · 정하면 \"내 모음\" 메뉴만 열리는 관리자가 됩니다.");
        return new SiteCollectionManagerView(user.getUsername(), names.known(user.getId()), note, held.isEmpty());
    }

    private Optional<AdminUser> administrator(User user) {
        return admins.of(user.getId()).filter(admin -> !admin.managedAsMember());
    }

    /** Gives the locked collection to the account; a blank {@code username} to nobody. */
    @Transactional
    public void assign(SiteCollection site, String username) {
        var user = username == null || username.isBlank() ? null : members.activeByUsername(username)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "manager", "담당자로 정할 회원을 찾을 수 없습니다."));
        var before = site.getManagerId();
        var after = user == null ? null : user.getId();
        if (Objects.equals(before, after)) {
            return;
        }
        if (after != null && collections.findByManagerId(after).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "manager", "이미 다른 모음을 맡고 있는 담당자입니다.");
        }
        site.assign(after);
        collections.flush();
        if (before != null) {
            admins.of(before).filter(admin -> !admin.managedAsMember()
                    && admin.getUser().getStatus() != MemberStatus.WITHDRAWN).ifPresent(this::release);
        }
        if (user != null) {
            var adminId = administrator(user).map(AdminUser::getId).orElseGet(() ->
                    adminUsers.appoint(new AdminUserAppointRequest(user.getUsername(), false)).id());
            permissions.grant(adminId, SiteCollectionDesk.MENU);
        }
        audit.recordAdminAction(AuditAction.SITE_COLLECTION_ASSIGN, String.valueOf(site.getId()),
                "manager=" + (after == null ? "none" : after));
    }

    private void release(AdminUser admin) {
        if (!permissions.revoke(admin.getId(), SiteCollectionDesk.MENU) && admin.isAppointed()) {
            adminUsers.delete(admin.getId());
        }
    }

    /** Someone no longer an administrator looks after nothing. */
    @EventListener
    @Transactional
    public void onAdministratorRemoved(AdministratorRemovedEvent event) {
        collections.findByManagerId(event.userId()).ifPresent(site -> site.assign(null));
    }
}
