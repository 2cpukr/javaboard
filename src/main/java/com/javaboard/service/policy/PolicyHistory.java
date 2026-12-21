package com.javaboard.service.policy;

import com.javaboard.domain.policy.PolicyDraft;
import com.javaboard.domain.policy.PolicyVersion;
import com.javaboard.dto.policy.PolicyAdminState;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.dto.policy.PolicyPageDays;
import com.javaboard.dto.policy.PolicyVersionContent;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.policy.PolicyDraftRepository;
import com.javaboard.repository.policy.PolicyVersionRepository;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reads the policy documents' drafts and versions ({@link PolicyPublishing}) for the admin screen and the public page. */
@Service
public class PolicyHistory {

    private final PolicyDocuments documents;
    private final PolicyDraftRepository drafts;
    private final PolicyVersionRepository versions;
    private final DisplayTime displayTime;

    public PolicyHistory(PolicyDocuments documents, PolicyDraftRepository drafts, PolicyVersionRepository versions,
                         DisplayTime displayTime) {
        this.documents = documents;
        this.drafts = drafts;
        this.versions = versions;
        this.displayTime = displayTime;
    }

    /** Each document's draft, scheduled and earlier versions, by document id; three queries for all documents. */
    @Transactional(readOnly = true)
    public Map<String, PolicyAdminState> adminStates(List<PolicyDocumentView> official) {
        var savedDrafts = drafts.findAll().stream().collect(Collectors.toMap(PolicyDraft::getPolicyId, Function.identity()));
        var live = versions.findLive().stream().collect(Collectors.groupingBy(PolicyVersion::getPolicyId));
        var earlier = versions.findEarlier().stream().collect(Collectors.groupingBy(PolicyVersionRepository.Summary::policyId));
        return official.stream().collect(Collectors.toMap(PolicyDocumentView::id, view -> state(view,
                Optional.ofNullable(savedDrafts.get(view.id())), live.getOrDefault(view.id(), List.of()),
                earlier.getOrDefault(view.id(), List.of()))));
    }

    private PolicyAdminState state(PolicyDocumentView view, Optional<PolicyDraft> draft, List<PolicyVersion> live,
                                   List<PolicyVersionRepository.Summary> earlier) {
        var latest = live.isEmpty() ? view.content() : live.getLast().getContent();
        var official = live.stream().filter(version -> !version.scheduled()).findFirst();
        var since = official.map(version -> day(version.getEffectiveAt())).orElse(view.updatedAt());
        var scheduled = live.stream().filter(PolicyVersion::scheduled).findFirst()
                .map(version -> new PolicyAdminState.Scheduled(version.getId(), day(version.getEffectiveAt())))
                .orElse(null);
        var versions = new ArrayList<PolicyAdminState.Published>();
        if (view.written()) {
            versions.add(official.map(version -> new PolicyAdminState.Published(version.getId(), since, null,
                            publisher(version.getPublishedBy())))
                    .orElseGet(() -> new PolicyAdminState.Published(null, since, null, "")));
        }
        earlier.forEach(version -> versions.add(new PolicyAdminState.Published(version.id(), day(version.effectiveAt()),
                day(version.retiredAt()), publisher(version.publishedBy()))));
        return new PolicyAdminState(view.id(), draft.map(PolicyDraft::getContent).orElse(view.content()),
                draft.map(PolicyDraft::getUpdatedAt).map(displayTime::formatMinutes).orElse(null),
                draft.filter(saved -> !saved.getContent().equals(latest)).isPresent(), since, scheduled,
                List.copyOf(versions));
    }

    private static String publisher(String username) {
        return username == null ? "" : username;
    }

    /** A version of the document with its text (404 for another document's or an unknown one). */
    @Transactional(readOnly = true)
    public PolicyVersionContent content(String id, long versionId) {
        var document = documents.find(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, PolicyDocumentService.NOT_FOUND));
        return versions.findByIdAndPolicyId(versionId, document.id()).map(version -> content(document, version))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, PolicyPublishing.VERSION_NOT_FOUND));
    }

    /**
     * The days on the public page ({@code yyyy-MM-dd}): when the official text took effect (a typo fix keeps it) and when
     * a scheduled version will; either may be null (no version yet, or none scheduled).
     */
    @Transactional(readOnly = true)
    public PolicyPageDays pageDays(String id) {
        String effective = null;
        String upcoming = null;
        for (var version : versions.findLiveSummaries(id)) {
            if (version.promotedAt() == null) {
                upcoming = day(version.effectiveAt());
            } else {
                effective = day(version.effectiveAt());
            }
        }
        return new PolicyPageDays(effective, upcoming);
    }

    /** The document's scheduled version with its text, for reading it before its day. */
    @Transactional(readOnly = true)
    public Optional<PolicyVersionContent> upcoming(String id) {
        return documents.find(id).flatMap(document -> versions.findScheduledVersion(document.id())
                .map(version -> content(document, version)));
    }

    private PolicyVersionContent content(PolicyDocument document, PolicyVersion version) {
        return new PolicyVersionContent(document.title(), version.getContent(), day(version.getEffectiveAt()),
                version.scheduled());
    }

    private String day(Instant time) {
        return displayTime.formatDate(time);
    }
}
