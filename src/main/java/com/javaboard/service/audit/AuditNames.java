package com.javaboard.service.audit;

import com.javaboard.service.common.NameFiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What people read instead of the stored codes of the audit logs: the names of the actions and of the kinds of record,
 * from every {@code audit-names/*.txt} on the class path ({@code core.txt} says how one is written; a site adds a file
 * of its own). A code without a name is shown as it is. Templates use it as {@code @auditNames}.
 */
@Component("auditNames")
public class AuditNames {

    private final Map<String, String> actions = new HashMap<>();
    private final Map<String, String> targets = new HashMap<>();
    private final Map<String, AuditTargetName> records;

    @Autowired
    public AuditNames(List<AuditTargetName> records) {
        this(NameFiles.read("audit-names"), records);
    }

    AuditNames(String text, List<AuditTargetName> records) {
        this.records = records.stream().collect(Collectors.toMap(AuditTargetName::type, record -> record));
        Map<String, String> part = null;
        for (var line : NameFiles.lines(text)) {
            var starts = NameFiles.part(line);
            if (starts != null) {
                part = starts.equals("actions") ? actions : starts.equals("targets") ? targets : null;
                continue;
            }
            var words = line.split(" = ", 2);
            if (part == null || words.length < 2) {
                throw new IllegalStateException("Not an audit name: " + line);
            }
            if (part.putIfAbsent(words[0], words[1]) != null) {
                throw new IllegalStateException("Audit code named twice: " + words[0]);
            }
        }
    }

    /** The action's name, e.g. {@code 회원 정보 보기}. */
    public String action(String code) {
        return actions.getOrDefault(code, code);
    }

    /** The codes of the actions whose name has the word in it. */
    public List<String> actionsNamed(String word) {
        var lower = word.toLowerCase(Locale.ROOT);
        return actions.entrySet().stream().filter(entry -> entry.getValue().toLowerCase(Locale.ROOT).contains(lower))
                .map(Map.Entry::getKey).sorted().toList();
    }

    /** The changed record: its kind and number, e.g. {@code 글 #12}. */
    public String target(String type, String id) {
        var kind = targets.getOrDefault(type, type);
        return id == null ? kind : kind + (AuditTargetName.number(id).isPresent() ? " #" : " ") + id;
    }

    /** The same with what the record is called now, e.g. {@code 자유게시판 (게시판 #3)}; asks the owner of the record. */
    public String namedTarget(String type, String id) {
        var plain = target(type, id);
        var record = records.get(type);
        return record == null || id == null ? plain
                : record.name(id).map(name -> name + " (" + plain + ")").orElse(plain);
    }
}
