package com.javaboard.service.block;

import com.javaboard.dto.block.IpBlockAdminView;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The reasons the IP block dialog offers to press instead of typing (user request 2027-01-01): a few that are always
 * there, then those administrators wrote on the blocks there are now, the most used first. Nothing is stored for it.
 */
@Component
public class IpBlockReasons {

    static final List<String> ALWAYS = List.of("데이터센터", "수집 봇", "공격 시도", "광고 글");
    static final int MAX_WRITTEN = 6;
    /** A longer one is a note on its own block, not a reason to use again. */
    static final int MAX_LENGTH = 30;

    private final List<RecordedAddress> records;

    public IpBlockReasons(List<RecordedAddress> records) {
        this.records = records;
    }

    public List<String> of(List<IpBlockAdminView> blocks) {
        var automatic = records.stream().flatMap(record -> record.reasons().stream()).collect(Collectors.toSet());
        var used = blocks.stream().map(IpBlockAdminView::reason).filter(Objects::nonNull).map(String::strip)
                .filter(reason -> !reason.isEmpty() && reason.length() <= MAX_LENGTH)
                .filter(reason -> !ALWAYS.contains(reason) && !automatic.contains(reason))
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        var written = used.keySet().stream()
                .sorted().sorted(Comparator.comparing(used::get, Comparator.reverseOrder()))
                .limit(MAX_WRITTEN);
        return Stream.concat(ALWAYS.stream(), written).toList();
    }
}
