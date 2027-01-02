package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.SiteCollectionManager;
import com.javaboard.dto.collection.SiteCollectionManagerRow;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.SiteCollectionManagerRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * 모음 관리자: the members who look after the site's 모음 together, as many as the administrators pick. They stay the members
 * they are and work on the site itself (마이페이지 "모음"), so they learn nothing of the admin area (user decision
 * 2026-12-24). A super administrator has no sign-in there and is not found ({@link MemberLookup}): they change it in the
 * admin area.
 */
@Service
public class SiteCollectionManagers {

    /** Enough for any site; the managers' own screen names them all. */
    static final int MAX = 50;

    private final SiteCollectionManagerRepository managers;
    private final MemberLookup members;
    private final MemberRecords records;
    private final MemberDisplayNames names;
    private final SiteCollectionStaff staff;
    private final DisplayTime displayTime;
    private final AuditRecorder audit;

    public SiteCollectionManagers(SiteCollectionManagerRepository managers, MemberLookup members, MemberRecords records,
                                  MemberDisplayNames names, SiteCollectionStaff staff, DisplayTime displayTime, AuditRecorder audit) {
        this.managers = managers;
        this.members = members;
        this.records = records;
        this.names = names;
        this.staff = staff;
        this.displayTime = displayTime;
        this.audit = audit;
    }

    /** All of them for the admin area, the first picked first. */
    @Transactional(readOnly = true)
    public List<SiteCollectionManagerRow> rows() {
        staff.requireReader();
        var all = managers.findAllByOrderById();
        var ids = all.stream().map(SiteCollectionManager::getUserId).toList();
        var nicknames = names.of(ids);
        var usernames = records.usernames(ids);
        return all.stream().map(manager -> new SiteCollectionManagerRow(manager.getUserId(),
                MemberDisplayNames.nameOf(nicknames, manager.getUserId()), usernames.get(manager.getUserId()),
                displayTime.formatDate(manager.getCreatedAt()))).toList();
    }

    /** Their nicknames, for the screen they share; one who has withdrawn is left out. */
    @Transactional(readOnly = true)
    public List<String> nicknames() {
        var ids = managers.findAllByOrderById().stream().map(SiteCollectionManager::getUserId).toList();
        var nicknames = names.of(ids);
        return ids.stream().map(id -> MemberDisplayNames.knownNameOf(nicknames, id)).filter(Objects::nonNull).toList();
    }

    /** The member with exactly this nickname or username. */
    @Transactional
    public void add(String text) {
        staff.requireManager();
        var asked = text == null ? "" : text.strip();
        if (asked.isEmpty()) {
            throw refused(HttpStatus.BAD_REQUEST, "닉네임이나 아이디를 입력하세요.");
        }
        var found = Stream.concat(members.activeByNickname(List.of(asked)).values().stream(),
                members.activeByUsername(asked).stream()).distinct().toList();
        if (found.isEmpty()) {
            throw refused(HttpStatus.NOT_FOUND, "닉네임이나 아이디가 똑같은 회원이 없습니다.");
        }
        if (found.size() > 1) {
            throw refused(HttpStatus.CONFLICT, "닉네임이 같은 회원과 아이디가 같은 회원이 서로 다릅니다. 넣을 회원의 다른 이름을 입력하세요.");
        }
        var member = found.getFirst();
        if (managers.existsByUserId(member.getId())) {
            throw refused(HttpStatus.CONFLICT, "이미 모음 관리자입니다.");
        }
        if (managers.count() >= MAX) {
            throw refused(HttpStatus.CONFLICT, "모음 관리자는 " + MAX + "명까지 정할 수 있습니다.");
        }
        managers.saveAndFlush(new SiteCollectionManager(member.getId()));
        audit.recordAdminAction(AuditAction.SITE_COLLECTION_ASSIGN, String.valueOf(member.getId()), "added");
    }

    /** What they put in stays, still under their name. */
    @Transactional
    public void remove(Long userId) {
        staff.requireManager();
        if (managers.removeUser(userId) > 0) {
            audit.recordAdminAction(AuditAction.SITE_COLLECTION_ASSIGN, String.valueOf(userId), "removed");
        }
    }

    private static BusinessException refused(HttpStatus status, String message) {
        return new BusinessException(status, "member", message);
    }
}
