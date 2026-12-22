package com.javaboard.service.policy;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.policy.PolicyDraft;
import com.javaboard.domain.policy.PolicyVersion;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.policy.PolicyDraftRepository;
import com.javaboard.repository.policy.PolicyVersionRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.settings.SiteSettingService;
import com.javaboard.service.settings.StoredSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Drafts and publications of the policy documents (사용자 결정 2026-12-21): saving keeps one draft per document that
 * only administrators see; publishing makes the draft the official text at once or from a chosen day (scheduled), and
 * the official text it replaces becomes an earlier version. The official text stays in the document's site setting, so
 * the public page, sign-up and the app read it as before. A scheduled version takes effect when
 * {@link PolicyScheduleJob} finds its day has come ({@link #promoteDue}).
 */
@Service
public class PolicyPublishing {

    public static final String NO_DRAFT = "저장된 초안이 없습니다. 먼저 저장하세요.";
    public static final String NOTHING_NEW = "게시된 문서와 같은 초안입니다. 고친 뒤 저장하고 게시하세요.";
    public static final String NOT_SCHEDULED = "예약된 게시가 없습니다.";
    public static final String NOT_EARLIER = "이전 버전만 삭제할 수 있습니다.";
    public static final String NO_TYPO = "고친 곳이 없습니다.";
    public static final String NOTHING_PUBLISHED = "게시된 문서가 없어 오타 수정을 할 수 없습니다. 먼저 게시하세요.";
    public static final String VERSION_NOT_FOUND = "버전을 찾을 수 없습니다.";

    private final PolicyDocuments documents;
    private final PolicyDraftRepository drafts;
    private final PolicyVersionRepository versions;
    private final StoredSettings settings;
    private final SiteSettingService siteSettings;
    private final ServiceTimeZone serviceTimeZone;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;

    public PolicyPublishing(PolicyDocuments documents, PolicyDraftRepository drafts, PolicyVersionRepository versions,
                            StoredSettings settings, SiteSettingService siteSettings, ServiceTimeZone serviceTimeZone,
                            CurrentAdmin currentAdmin, AuditRecorder auditRecorder) {
        this.documents = documents;
        this.drafts = drafts;
        this.versions = versions;
        this.settings = settings;
        this.siteSettings = siteSettings;
        this.serviceTimeZone = serviceTimeZone;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
    }

    /** Overwrites the document's draft (line breaks kept as {@code \n}); the public page does not change. */
    @Transactional
    public void saveDraft(String id, String content) {
        var document = document(id);
        var text = normalize(content);
        drafts.findById(document.id()).ifPresentOrElse(draft -> draft.change(text),
                () -> drafts.save(new PolicyDraft(document.id(), text)));
        auditRecorder.recordAdminAction(AuditAction.POLICY_DRAFT_SAVE, document.id());
    }

    /**
     * Publishes the saved draft: at once when {@code effectiveDay} is empty or not after today (service time zone),
     * otherwise from that day's start. A version already scheduled is replaced. Refused while the draft is what is
     * already published or scheduled.
     */
    @Transactional
    public void publish(String id, LocalDate effectiveDay) {
        var document = document(id);
        var draft = drafts.findById(document.id())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, NO_DRAFT));
        var live = live(document);
        var latest = live.isEmpty() ? official(document) : live.getLast().getContent();
        if (draft.getContent().equals(latest)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NOTHING_NEW);
        }
        live.stream().filter(PolicyVersion::scheduled).forEach(versions::delete);
        var now = Instant.now();
        var zone = serviceTimeZone.zone();
        var scheduled = effectiveDay != null && effectiveDay.isAfter(LocalDate.now(zone));
        var effectiveAt = scheduled ? effectiveDay.atStartOfDay(zone).toInstant() : now;
        versions.save(new PolicyVersion(document.id(), draft.getContent(), effectiveAt,
                currentAdmin.require().getUser().getUsername()));
        auditRecorder.recordAdminAction(AuditAction.POLICY_PUBLISH, document.id(),
                "effective=" + (scheduled ? effectiveDay : "now"));
        if (!scheduled) {
            promote(document, now);
        }
    }

    /**
     * Fixes a typo in the official text (사용자 결정 2026-12-22): {@code content} is the official text as the
     * administrator corrected it, not the draft, and replaces it in place, keeping its version and the day it took
     * effect; the text before is not kept (only the audit log records who fixed it and when). With {@code toDraft}
     * the changed lines are fixed in the saved draft too, where it still holds them ({@link PolicyTypoPatch}).
     */
    @Transactional
    public TypoFix fixTypo(String id, String content, boolean toDraft) {
        var document = document(id);
        var text = normalize(content);
        var official = live(document).stream().filter(version -> !version.scheduled()).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, NOTHING_PUBLISHED));
        var before = official.getContent();
        if (text.equals(before)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NO_TYPO);
        }
        var fix = new TypoFix(0, 0);
        if (toDraft) {
            var draft = drafts.findById(document.id());
            if (draft.isPresent()) {
                var patched = PolicyTypoPatch.apply(before, text, draft.get().getContent());
                draft.get().change(patched.draft());
                fix = new TypoFix(patched.fixed(), patched.missed());
            }
        }
        official.correct(text);
        siteSettings.storeValue(document.settingKey(), text);
        auditRecorder.recordAdminAction(AuditAction.POLICY_TYPO_FIX, document.id(),
                toDraft ? "draft_fixed=" + fix.draftFixed() + ", draft_missed=" + fix.draftMissed() : null);
        return fix;
    }

    /** What a typo fix did to the draft: changed runs of lines carried over, and those the draft no longer held. */
    public record TypoFix(int draftFixed, int draftMissed) {
    }

    /** The official text now, for fixing a typo in it (empty before anything was published or written). */
    @Transactional(readOnly = true)
    public String officialText(String id) {
        return official(document(id));
    }

    private static String normalize(String content) {
        return content.replace("\r\n", "\n").replace('\r', '\n');
    }

    /** Takes back the document's scheduled version; the official text stays. */
    @Transactional
    public void cancelScheduled(String id) {
        var document = document(id);
        var scheduled = live(document).stream().filter(PolicyVersion::scheduled).toList();
        if (scheduled.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, NOT_SCHEDULED);
        }
        versions.deleteAll(scheduled);
        auditRecorder.recordAdminAction(AuditAction.POLICY_SCHEDULE_CANCEL, document.id());
    }

    /** Deletes an earlier version (one another version replaced); the official and scheduled ones cannot be. */
    @Transactional
    public void deleteVersion(String id, long versionId) {
        var document = document(id);
        var version = versions.findByIdAndPolicyId(versionId, document.id())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, VERSION_NOT_FOUND));
        if (!version.retired()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NOT_EARLIER);
        }
        versions.delete(version);
        auditRecorder.recordAdminAction(AuditAction.POLICY_VERSION_DELETE, document.id(), "version=" + versionId);
    }

    /** The documents whose scheduled version's day has come; each is then promoted on its own ({@link #promote(String)}). */
    @Transactional(readOnly = true)
    public List<String> due() {
        return versions.findDuePolicyIds(Instant.now());
    }

    /** Makes the document's newest version whose day has come the official text, retiring the ones before it. */
    @Transactional
    public void promote(String id) {
        documents.find(id).ifPresent(document -> promote(document, Instant.now()));
    }

    private void promote(PolicyDocument document, Instant now) {
        var live = live(document);
        var due = live.stream().filter(version -> !version.getEffectiveAt().isAfter(now)).reduce((a, b) -> b);
        if (due.isEmpty()) {
            return;
        }
        var official = due.get();
        live.stream().filter(version -> version != official && !version.getEffectiveAt().isAfter(now))
                .forEach(version -> version.retire(official.getEffectiveAt()));
        if (official.scheduled()) {
            official.promote(now);
            siteSettings.storeValue(document.settingKey(), official.getContent());
        }
    }

    /**
     * The document's official and scheduled versions, locked, oldest first. The official text written before versions
     * were kept gets its version first, so publishing over it keeps it as an earlier version.
     */
    private List<PolicyVersion> live(PolicyDocument document) {
        var live = versions.lockLive(document.id());
        if (live.stream().noneMatch(version -> !version.scheduled())) {
            var stored = settings.rows(List.of(document.settingKey())).get(document.settingKey());
            if (stored != null && !stored.getSettingValue().isBlank()) {
                versions.saveAndFlush(PolicyVersion.earlier(document.id(), stored.getSettingValue(), stored.getUpdatedAt()));
                live = versions.lockLive(document.id());
            }
        }
        return live;
    }

    private String official(PolicyDocument document) {
        return settings.value(document.settingKey()).orElse("");
    }

    private PolicyDocument document(String id) {
        return documents.find(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, PolicyDocumentService.NOT_FOUND));
    }
}
