package com.javaboard.service.admin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberStatus;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Which admin menus an administrator (ADMIN) may view or change, stored as {@code ADMIN_MENU} rules about
 * {@code ADMIN:<admin id>}. Super administrators see and change them; super administrators themselves always
 * have every menu, and menus open to every administrator (the dashboard) are not granted.
 * <p>
 * A super administrator may trust an administrator to do the same ({@link AdminUser#isMenuGranter()}), within limits
 * checked here: only menus and levels they have themselves ({@link #limits}; a level above it stays as it is), and
 * not for themselves, super administrators or others trusted so. Trusting stays with super administrators.
 * <p>
 * Changes are audited as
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
    private final AdminMenuAccess access;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public AdminPermissionService(AdminUserRepository admins, AclPolicyRepository rules, AdminMenuRegistry menus,
                                  AdminMenuAccess access, CurrentAdmin currentAdmin, AuditRecorder auditRecorder,
                                  AclRuleStore ruleStore) {
        this.access = access;
        this.ruleStore = ruleStore;
        this.admins = admins;
        this.rules = rules;
        this.menus = menus;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    /** The highest level the signed-in administrator may give on each menu that is granted per administrator. */
    @Transactional(readOnly = true)
    public Map<String, AdminMenuLevel> limits() {
        return limitsOf(requireGranter());
    }

    /** The administrators whose levels the signed-in one may change. */
    @Transactional(readOnly = true)
    public Set<Long> changeable() {
        var actor = requireGranter();
        return admins.findAllByUser_StatusNotOrderByIdAsc(MemberStatus.WITHDRAWN).stream()
                .filter(admin -> admin.getAdminRole() != AdminRole.SUPER_ADMIN && !admin.managedAsMember())
                .filter(admin -> refusal(actor, admin) == null)
                .map(AdminUser::getId).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public AdminMenuPermissionsView view(Long adminUserId) {
        var actor = requireGranter();
        return view(actor, findChangeable(actor, adminUserId));
    }

    /**
     * Replaces the menu levels of the administrator; menus left out become NONE, except the ones above the signed-in
     * administrator's own level, which stay. {@code menuGranter} (null: as it is) is for super administrators.
     */
    @Transactional
    public AdminMenuPermissionsView update(Long adminUserId, Map<String, AdminMenuLevel> levels, Boolean menuGranter) {
        var actor = requireGranter();
        if (menuGranter != null) {
            currentAdmin.requireSuperAdmin();
        }
        var target = findChangeable(actor, adminUserId);
        for (var key : levels.keySet()) {
            if (menus.find(key).isEmpty() || !menus.isGrantable(key)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "menus", "권한을 줄 수 없는 관리자 메뉴입니다: " + key);
            }
        }
        var current = rulesAbout(target);
        var limits = limitsOf(actor);
        var result = resulting(levelsIn(current), levels, limits);
        var kept = result.keySet().stream().filter(key -> !levels.containsKey(key)).collect(Collectors.toSet());
        var subjectKey = String.valueOf(target.getId());
        // Rules on menus that cannot be given now (e.g. of a module taken out) are cleared by super administrators only.
        var clearsAll = actor.getAdminRole() == AdminRole.SUPER_ADMIN;
        ruleStore.replaceDefaultAllow(current,
                current.stream().filter(AclPolicy::isDefaultAllow).filter(rule -> !kept.contains(rule.getResourceKey()))
                        .filter(rule -> clearsAll || limits.containsKey(rule.getResourceKey())).toList(),
                result.entrySet().stream().filter(entry -> !kept.contains(entry.getKey()))
                        .flatMap(entry -> entry.getValue().permissions().stream().map(permission -> AclPolicy.allow(
                                AdminMenuAccess.RESOURCE_TYPE, entry.getKey(), permission, AclSubjectType.ADMIN, subjectKey)))
                        .toList());
        var detail = "menus=" + result.entrySet().stream().map(entry -> entry.getKey() + ":" + entry.getValue())
                .collect(Collectors.joining(","));
        if (menuGranter != null && menuGranter != target.isMenuGranter()) {
            target.setMenuGranter(menuGranter);
            detail = "menu_granter=" + menuGranter + ", " + detail;
        }
        auditRecorder.recordAdminAction(AuditAction.ADMIN_PERMISSION_UPDATE, subjectKey, detail);
        return view(actor, target);
    }

    /** The levels above NONE after the save, by menu key; refuses one above the limit or on a menu that must stay. */
    private Map<String, AdminMenuLevel> resulting(Map<String, AdminMenuLevel> stored, Map<String, AdminMenuLevel> wanted,
                                                  Map<String, AdminMenuLevel> limits) {
        var result = new TreeMap<String, AdminMenuLevel>();
        limits.forEach((key, limit) -> {
            var now = stored.getOrDefault(key, AdminMenuLevel.NONE);
            var level = wanted.getOrDefault(key, now.compareTo(limit) > 0 ? now : AdminMenuLevel.NONE);
            if (wanted.containsKey(key) && (level.compareTo(limit) > 0 || now.compareTo(limit) > 0)) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "menus",
                        "'" + menus.label(key) + "'은(는) 내가 가진 권한까지만 바꿀 수 있습니다. 화면을 새로 고친 뒤 다시 저장해 주세요.");
            }
            if (level != AdminMenuLevel.NONE) {
                result.put(key, level);
            }
        });
        return result;
    }

    /**
     * Drops every admin menu rule about a deleted or promoted administrator, so nothing is left for an id that a
     * database might hand out again, and what they were trusted with. The caller has checked who asks.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeAll(AdminUser admin) {
        admin.setMenuGranter(false);
        ruleStore.deleteBySubject(AclSubjectType.ADMIN, String.valueOf(admin.getId()));
    }

    /** A super administrator, or an administrator trusted to give menu permissions. */
    private AdminUser requireGranter() {
        var actor = currentAdmin.require();
        if (actor.getAdminRole() != AdminRole.SUPER_ADMIN && !actor.isMenuGranter()) {
            throw new AccessDeniedException("Giving menu permissions needs a super administrator or their trust");
        }
        return actor;
    }

    private Map<String, AdminMenuLevel> limitsOf(AdminUser actor) {
        return menus.grantable().stream().collect(Collectors.toMap(AdminMenuRegistry.Menu::key,
                menu -> actor.getAdminRole() == AdminRole.SUPER_ADMIN ? AdminMenuLevel.MANAGE : access.ownLevel(menu.key())));
    }

    /** Why the signed-in administrator may not change this administrator's levels, or null when they may. */
    private static String refusal(AdminUser actor, AdminUser target) {
        if (actor.getAdminRole() == AdminRole.SUPER_ADMIN) {
            return null;
        }
        if (target.getId().equals(actor.getId())) {
            return "자기 메뉴 권한은 바꿀 수 없습니다.";
        }
        return target.isMenuGranter() ? "메뉴 권한 주기를 맡은 관리자의 권한은 최고 관리자만 바꿀 수 있습니다." : null;
    }

    private List<AclPolicy> rulesAbout(AdminUser admin) {
        return rules.findByResourceTypeAndSubjectTypeAndSubjectKey(AdminMenuAccess.RESOURCE_TYPE, AclSubjectType.ADMIN,
                String.valueOf(admin.getId()));
    }

    private AdminUser findChangeable(AdminUser actor, Long adminUserId) {
        var target = admins.findById(adminUserId)
                .filter(admin -> admin.getUser().getStatus() != MemberStatus.WITHDRAWN && !admin.managedAsMember())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "관리자 계정을 찾을 수 없습니다."));
        if (target.getAdminRole() == AdminRole.SUPER_ADMIN) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "최고 관리자는 항상 모든 메뉴를 쓸 수 있어 권한을 정하지 않습니다.");
        }
        var refusal = refusal(actor, target);
        if (refusal != null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, refusal);
        }
        return target;
    }

    /** The stored levels by menu key, as the screen shows them. */
    private static Map<String, AdminMenuLevel> levelsIn(List<AclPolicy> rules) {
        return rules.stream().filter(AclPolicy::isDefaultAllow).collect(Collectors.groupingBy(AclPolicy::getResourceKey,
                Collectors.collectingAndThen(Collectors.mapping(AclPolicy::getAction, Collectors.toSet()), AdminMenuLevel::of)));
    }

    private AdminMenuPermissionsView view(AdminUser actor, AdminUser admin) {
        var all = rulesAbout(admin);
        var levels = levelsIn(all);
        return new AdminMenuPermissionsView(admin.getId(),
                actor.getAdminRole() == AdminRole.SUPER_ADMIN ? admin.getUser().getUsername() : null,
                menus.grantable().stream().map(menu -> new AdminMenuPermissionsView.Menu(menu.key(), menu.label(),
                        levels.getOrDefault(menu.key(), AdminMenuLevel.NONE))).toList(),
                (int) all.stream().filter(rule -> !rule.isDefaultAllow()).count(), admin.isMenuGranter());
    }
}
