package com.javaboard.service.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.security.AdminUser;
import com.javaboard.dto.admin.AdminMenuPermissionsView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.service.acl.AclRuleStore;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.security.menu.AdminMenuLevel;
import com.javaboard.security.menu.AdminMenuRegistry;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Which admin menus an administrator (ADMIN) may view or change, stored as {@code ADMIN_MENU} rules about
 * {@code ADMIN:<admin id>}. Only super administrators see and change them; super administrators themselves always
 * have every menu, and menus open to every administrator (the dashboard) are not granted. Changes are audited as
 * {@code ADMIN_PERMISSION_UPDATE} in the same transaction. Levels are ALLOW rules at the default priority; other
 * rules about the administrator (DENY, other priorities) are kept on save, win over a level that clashes with them,
 * and are counted as {@code hiddenRules}.
 */
@Service
public class AdminPermissionService {

    private final AdminUserRepository admins;
    private final AclPolicyRepository rules;
    private final AclRuleStore ruleStore;
    private final AdminMenuRegistry menus;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public AdminPermissionService(AdminUserRepository admins, AclPolicyRepository rules, AdminMenuRegistry menus,
                                  CurrentAdmin currentAdmin, AuditRecorder auditRecorder, AclRuleStore ruleStore) {
        this.ruleStore = ruleStore;
        this.admins = admins;
        this.rules = rules;
        this.menus = menus;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public AdminMenuPermissionsView view(Long adminUserId) {
        currentAdmin.requireSuperAdmin();
        return view(findGrantable(adminUserId));
    }

    /** Replaces every menu level of the administrator; menus left out become NONE. */
    @Transactional
    public AdminMenuPermissionsView update(Long adminUserId, Map<String, AdminMenuLevel> levels) {
        currentAdmin.requireSuperAdmin();
        var target = findGrantable(adminUserId);
        for (var key : levels.keySet()) {
            if (menus.find(key).isEmpty() || menus.openToEveryAdmin(key)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "menus", "권한을 줄 수 없는 관리자 메뉴입니다: " + key);
            }
        }
        var subjectKey = String.valueOf(target.getId());
        var granted = menus.grantable().stream().filter(menu -> levels.getOrDefault(menu.key(), AdminMenuLevel.NONE)
                != AdminMenuLevel.NONE).toList();
        ruleStore.replaceDefaultAllow(rulesAbout(target), granted.stream().flatMap(menu -> levels.get(menu.key()).permissions().stream()
                .map(permission -> AclPolicy.allow(AdminMenuAccess.RESOURCE_TYPE, menu.key(), permission,
                        AclSubjectType.ADMIN, subjectKey))).toList());
        auditRecorder.recordAdminAction(AuditAction.ADMIN_PERMISSION_UPDATE, subjectKey, "menus=" + granted.stream()
                .map(menu -> menu.key() + ":" + levels.get(menu.key())).collect(Collectors.joining(",")));
        return view(target);
    }

    /** Lets the administrator manage one more menu; the others stay as they are. */
    @Transactional
    public void grant(Long adminUserId, String menu) {
        change(adminUserId, menu, AdminMenuLevel.MANAGE);
    }

    /** Takes one menu away; tells whether the administrator still has a rule about any menu. */
    @Transactional
    public boolean revoke(Long adminUserId, String menu) {
        change(adminUserId, menu, AdminMenuLevel.NONE);
        return !rulesAbout(findGrantable(adminUserId)).isEmpty();
    }

    private void change(Long adminUserId, String menu, AdminMenuLevel level) {
        var levels = new HashMap<String, AdminMenuLevel>();
        view(adminUserId).menus().forEach(now -> levels.put(now.key(), now.level()));
        levels.put(menu, level);
        update(adminUserId, levels);
    }

    /**
     * Drops every admin menu rule about a deleted administrator, so nothing is left for an id that a database might
     * hand out again. Called by the deletion, which has checked the caller.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeAll(Long adminUserId) {
        ruleStore.deleteBySubject(AclSubjectType.ADMIN, String.valueOf(adminUserId));
    }

    private List<AclPolicy> rulesAbout(AdminUser admin) {
        return rules.findByResourceTypeAndSubjectTypeAndSubjectKey(AdminMenuAccess.RESOURCE_TYPE, AclSubjectType.ADMIN,
                String.valueOf(admin.getId()));
    }

    private AdminUser findGrantable(Long adminUserId) {
        var target = admins.findById(adminUserId)
                .filter(admin -> admin.getUser().getStatus() != MemberStatus.WITHDRAWN)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "관리자 계정을 찾을 수 없습니다."));
        if (target.getAdminRole() == AdminRole.SUPER_ADMIN) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "슈퍼 관리자는 항상 모든 메뉴를 쓸 수 있어 권한을 정하지 않습니다.");
        }
        return target;
    }

    private AdminMenuPermissionsView view(AdminUser admin) {
        var all = rulesAbout(admin);
        var shown = all.stream().filter(AclPolicy::isDefaultAllow).toList();
        Map<String, EnumSet<AclPermission>> stored = shown.stream()
                .collect(Collectors.groupingBy(AclPolicy::getResourceKey,
                        Collectors.mapping(AclPolicy::getAction, Collectors.toCollection(() -> EnumSet.noneOf(AclPermission.class)))));
        return new AdminMenuPermissionsView(admin.getId(), admin.getUser().getUsername(), menus.grantable().stream()
                .map(menu -> new AdminMenuPermissionsView.Menu(menu.key(), menu.label(),
                        AdminMenuLevel.of(stored.getOrDefault(menu.key(), EnumSet.noneOf(AclPermission.class)))))
                .toList(), all.size() - shown.size());
    }
}
