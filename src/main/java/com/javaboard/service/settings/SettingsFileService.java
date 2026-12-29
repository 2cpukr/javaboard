package com.javaboard.service.settings;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.common.Sha256;
import com.javaboard.dto.settings.SettingsFile;
import com.javaboard.dto.settings.SettingsFileApplyRequest;
import com.javaboard.dto.settings.SettingsFileChoices;
import com.javaboard.dto.settings.SettingsFileComparison;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.SettingsFilePart.Proposal;
import com.javaboard.service.settings.SettingsFilePart.Upload;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The site's settings as one file a super administrator downloads, and puts back later or on another site (사용자 결정
 * 2026-12-29). What goes in is chosen when downloading: setting values by group ({@link SettingValuesFile}) and the
 * {@link SettingsFilePart}s. An upload is not chosen from: it is compared with the site now, and all of what differs is
 * applied together or not at all, only while the site is still as it was shown (409).
 */
@Service
public class SettingsFileService {

    public static final String MENU = "settings-file";
    public static final String NOT_OURS = "설정 파일 화면에서 내려받은 파일이 아닙니다.";
    static final String NOTHING_CHOSEN = "담을 것을 하나 이상 고르세요.";
    static final String CHANGED_MEANWHILE = "그사이 사이트가 바뀌어 적용하지 않았습니다. 파일을 다시 고르면 지금과 다른 것이 보입니다.";

    private final SettingValuesFile values;
    private final List<SettingsFilePart<?>> parts;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final JsonMapper json;
    private final Validator validator;

    public SettingsFileService(SettingValuesFile values, List<SettingsFilePart<?>> parts, AuditRecorder auditRecorder,
                               DisplayTime displayTime, JsonMapper json, Validator validator) {
        this.values = values;
        this.parts = parts;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.json = json;
        this.validator = validator;
    }

    @Transactional(readOnly = true)
    public SettingsFileChoices choices() {
        return new SettingsFileChoices(values.groups(), values.titleGroup(), parts.stream()
                .map(part -> new SettingsFileChoices.Part(part.key(), part.title(), part.note(), part.checked())).toList());
    }

    /** The chosen things now. What was downloaded is recorded, as it tells how the site is protected. */
    @Transactional
    public SettingsFile download(Set<Long> groups, Set<String> chosen) {
        var content = new LinkedHashMap<String, JsonNode>();
        parts.stream().filter(part -> chosen.contains(part.key()))
                .forEach(part -> content.put(part.key(), json.valueToTree(part.content())));
        if (groups.isEmpty() && content.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NOTHING_CHOSEN);
        }
        var settings = values.of(groups);
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_FILE_DOWNLOAD, null, "settings=" + settings.size()
                + content.keySet().stream().map(key -> ", " + key).collect(Collectors.joining()));
        return new SettingsFile(SettingsFile.FORMAT, Instant.now().toString(), settings, content);
    }

    /** What the file would change, and what of it cannot be; what the file does not name stays as it is. */
    @Transactional(readOnly = true)
    public SettingsFileComparison compare(SettingsFile file, Upload upload) {
        return comparison(file, proposals(file, upload));
    }

    /** Applies everything {@link #compare} showed. */
    @Transactional
    public void apply(SettingsFileApplyRequest request, Upload upload) {
        var proposals = proposals(request.file(), upload);
        var comparison = comparison(request.file(), proposals);
        if (!comparison.seen().equals(request.seen())) {
            throw new BusinessException(HttpStatus.CONFLICT, CHANGED_MEANWHILE);
        }
        values.apply(comparison.changes());
        proposals.values().stream().filter(Proposal::changes).forEach(proposal -> proposal.apply().run());
    }

    private SettingsFileComparison comparison(SettingsFile file, Map<String, Proposal> proposals) {
        var changes = new ArrayList<SettingsFileComparison.Change>();
        var refused = new ArrayList<SettingsFileComparison.Refused>();
        values.compare(file.settings(), changes, refused);
        var changed = new ArrayList<SettingsFileComparison.Part>();
        proposals.forEach((key, proposal) -> {
            if (proposal.shown()) {
                changed.add(new SettingsFileComparison.Part(key, proposal.title(), proposal.note(), proposal.folded(),
                        proposal.lines(), proposal.boards()));
            }
            refused.addAll(proposal.refused());
        });
        return new SettingsFileComparison(savedAt(file), changes, changed, refused,
                Sha256.hex(changes + "\n" + changed + "\n" + refused));
    }

    private Map<String, Proposal> proposals(SettingsFile file, Upload upload) {
        if (!SettingsFile.FORMAT.equals(file.format()) || file.settings().isEmpty() && file.parts().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NOT_OURS);
        }
        var proposals = new LinkedHashMap<String, Proposal>();
        for (var part : parts) {
            var uploaded = file.parts().get(part.key());
            if (uploaded != null) {
                proposals.put(part.key(), propose(part, uploaded, upload));
            }
        }
        return proposals;
    }

    private <C> Proposal propose(SettingsFilePart<C> part, JsonNode uploaded, Upload upload) {
        try {
            var content = json.treeToValue(uploaded, part.contentType());
            if (content != null && validator.validate(content).isEmpty()) {
                return part.propose(content, upload);
            }
        } catch (JacksonException unreadable) {
            // Told below, like content that breaks a rule.
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "파일의 \"" + part.title() + "\"을 읽을 수 없습니다. 내려받은 파일을 고치지 않고 올리세요.");
    }

    private String savedAt(SettingsFile file) {
        try {
            return file.savedAt() == null ? null : displayTime.formatMinutes(Instant.parse(file.savedAt()));
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
