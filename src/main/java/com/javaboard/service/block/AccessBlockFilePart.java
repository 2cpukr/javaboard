package com.javaboard.service.block;

import com.javaboard.domain.security.AccessBlock;
import com.javaboard.dto.block.IpBlockRequest;
import com.javaboard.dto.settings.SettingsFileComparison.Line;
import com.javaboard.dto.settings.SettingsFileComparison.Refused;
import com.javaboard.service.settings.SettingsFilePart;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The blocks of one kind in the settings file. Uploading only adds: a value blocked here already stays as it is, and
 * none is deleted (사용자 결정 2026-12-29). Blocks past their end are neither written nor added.
 */
abstract class AccessBlockFilePart implements SettingsFilePart<AccessBlockFilePart.Content> {

    /** The most blocks one file may hold. */
    static final int MAX = 10_000;
    private static final int SHOWN_LENGTH = 40;

    record Content(@NotNull @Size(max = MAX) List<@NotNull @Valid Entry> blocks) {
    }

    /** One block; {@code until} is {@code null} for no end. */
    record Entry(@NotNull String value, String reason, Instant until) {
    }

    /** A value in its stored form and as administrators read it, or why it is not taken. */
    record Checked(String value, String shown, String refusal) {
    }

    private final AccessBlockStore store;
    private final AccessBlockStore.Kind kind;
    private final String name;
    private final Validator validator;

    /** @param name what the blocks are called ("IP 차단") */
    AccessBlockFilePart(AccessBlockStore store, AccessBlockStore.Kind kind, String name, Validator validator) {
        this.store = store;
        this.kind = kind;
        this.name = name;
        this.validator = validator;
    }

    /** The value's stored form, or why it cannot be blocked; empty when it is not one at all. */
    abstract Optional<Checked> check(String value, Upload upload);

    /** What a value that is not one is refused with. */
    abstract String invalid();

    /** What the values are called ("도메인"). */
    abstract String unit();

    @Override
    public String title() {
        return name + " 목록";
    }

    @Override
    public String note() {
        return active().size() + "개";
    }

    @Override
    public Class<Content> contentType() {
        return Content.class;
    }

    @Override
    public Content content() {
        return new Content(active().stream()
                .map(block -> new Entry(block.getBlockValue(), block.getReason(), block.getExpiresAt())).toList());
    }

    private List<AccessBlock> active() {
        var now = Instant.now();
        return store.list(kind).stream().filter(block -> block.activeAt(now)).toList();
    }

    @Override
    public Proposal propose(Content uploaded, Upload upload) {
        var now = Instant.now();
        var present = store.list(kind).stream().map(AccessBlock::getBlockValue).collect(Collectors.toCollection(HashSet::new));
        int before = present.size();
        var added = new ArrayList<Entry>();
        var lines = new ArrayList<Line>();
        var refused = new ArrayList<Refused>();
        for (var entry : uploaded.blocks()) {
            if (entry.until() != null && !entry.until().isAfter(now)) {
                continue;
            }
            var checked = check(entry.value(), upload).orElseGet(() -> new Checked(null, shorten(entry.value()), invalid()));
            if (checked.value() != null && present.contains(checked.value())) {
                continue;
            }
            var refusal = checked.refusal() != null ? checked.refusal() : reasonRefusal(entry.reason());
            if (refusal != null) {
                refused.add(new Refused(name, checked.shown(), refusal));
                continue;
            }
            present.add(checked.value());
            added.add(new Entry(checked.value(), entry.reason(), entry.until()));
            lines.add(new Line(checked.shown(), entry.reason(), null));
        }
        return new Proposal(name + " " + added.size() + "개 더하기", "지금 있는 " + before + "개는 그대로 둡니다.", "더할 " + unit(),
                lines, refused, () -> store.addAll(kind, added.stream()
                .map(entry -> new AccessBlock(kind.type(), entry.value(), entry.reason(), entry.until())).toList()));
    }

    /** The rules a reason typed on the block screens passes. */
    private String reasonRefusal(String reason) {
        return validator.validateValue(IpBlockRequest.class, "reason", reason).stream().findFirst()
                .map(broken -> broken.getMessage()).orElse(null);
    }

    private static String shorten(String value) {
        return value.length() > SHOWN_LENGTH ? value.substring(0, SHOWN_LENGTH) + "…" : value;
    }
}
