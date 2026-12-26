package com.javaboard.service.member;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * The same member edited in two places at once (two administrators, or the member's own page in another tab or the
 * app): a form sends each field's value as it was when the form opened ({@code ...Before}) beside the new one, and only
 * what was changed in it is saved. A field left alone keeps what is stored now (the other change stays); a field changed
 * here that someone else changed meanwhile is refused (409, {@link #CONFLICT}). Without a {@code before} value the sent
 * value is saved as it is. Administrators' saves hold the member's row ({@link MemberLookup#lockChangeable}) so two never
 * interleave.
 */
public final class MemberEditMerge {

    public static final String CONFLICT = "다른 관리자가 먼저 이 회원의 정보를 바꿨습니다. 창을 닫고 다시 열어 주세요.";

    private MemberEditMerge() {
    }

    /** What to save for one text field: {@code sent}, or {@code current} when this form did not change it. */
    public static String field(String sent, String before, String current) {
        if (sent == null || before == null) {
            return sent;
        }
        if (same(sent, before)) {
            return current == null ? sent : current;
        }
        if (!same(current, before)) {
            throw new BusinessException(HttpStatus.CONFLICT, CONFLICT);
        }
        return sent;
    }

    /**
     * The codes to keep for a list of choices (groups, agreements): the ones stored now, with what this form added and
     * without what it removed, so a change made elsewhere to other choices stays.
     */
    public static List<String> choices(Collection<String> sent, Collection<String> before, Collection<String> current) {
        if (before == null) {
            return List.copyOf(sent);
        }
        var result = new LinkedHashSet<>(current);
        before.stream().filter(code -> !sent.contains(code)).forEach(result::remove);
        sent.stream().filter(code -> !before.contains(code)).forEach(result::add);
        return List.copyOf(result);
    }

    private static boolean same(String one, String other) {
        return Objects.equals(text(one), text(other));
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }
}
