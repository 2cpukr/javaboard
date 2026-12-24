package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.dto.collection.SiteCollectionManagerView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Who looks after each site collection: one manager each, and nobody two. The manager stays the member they are and works on
 * the site itself (마이페이지 "맡은 모음"), so they learn nothing of the admin area (user decision 2026-12-24). A super
 * administrator has no sign-in there and is not given one: they change every collection in the admin area.
 */
@Service
public class SiteCollectionManagers {

    private static final String NO_MEMBER_SIGN_IN = "최고 관리자는 회원 로그인이 없어 담당자로 정할 수 없습니다.";

    private final SiteCollectionRepository collections;
    private final MemberLookup members;
    private final MemberDisplayNames names;
    private final AdminAccounts admins;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder audit;

    public SiteCollectionManagers(SiteCollectionRepository collections, MemberLookup members, MemberDisplayNames names,
                                  AdminAccounts admins, CurrentAdmin currentAdmin, AuditRecorder audit) {
        this.collections = collections;
        this.members = members;
        this.names = names;
        this.admins = admins;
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
        boolean superAdmin = superAdministrator(user);
        var note = superAdmin ? NO_MEMBER_SIGN_IN
                : held.map(site -> "이미 \"" + site.getTitle() + "\"을(를) 맡고 있습니다.")
                        .orElse("정하면 마이페이지에 \"맡은 모음\"이 생깁니다. 관리자 권한은 주지 않습니다.");
        return new SiteCollectionManagerView(user.getUsername(), names.known(user.getId()), note, held.isEmpty() && !superAdmin);
    }

    private boolean superAdministrator(User user) {
        return admins.of(user.getId()).filter(admin -> admin.getAdminRole() == AdminRole.SUPER_ADMIN).isPresent();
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
        if (user != null && superAdministrator(user)) {
            throw new BusinessException(HttpStatus.CONFLICT, "manager", NO_MEMBER_SIGN_IN);
        }
        site.assign(after);
        audit.recordAdminAction(AuditAction.SITE_COLLECTION_ASSIGN, String.valueOf(site.getId()),
                "manager=" + (after == null ? "none" : after));
    }
}
