package com.javaboard.service.minigame.vote;

import com.javaboard.exception.BusinessException;
import com.javaboard.exception.InvalidFieldsException;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** The rules of a side's text: short, one line, no link. Banned words are checked on the form. */
public final class DailyVoteText {

    public static final int MAX_LENGTH = 15;
    /** An address, or a name ending like one; "Node.js" is a word. */
    private static final Pattern LINK = Pattern.compile("(?i)://|www\\.|\\.(com|net|org|kr|io|me|gg|ly|to|xyz|shop|site|info|biz|link)\\b");

    private DailyVoteText() {
    }

    static boolean fits(String text) {
        return !text.isEmpty() && text.codePointCount(0, text.length()) <= MAX_LENGTH;
    }

    /** The text as it is kept, spaces made single; refused at its {@code field} when it does not follow the rules. */
    static String clean(String typed, String field) {
        var text = typed == null ? "" : typed.strip().replaceAll("\\s+", " ");
        if (text.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, "두 칸을 모두 적어 주세요.");
        }
        if (!fits(text)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, "한 칸에 " + MAX_LENGTH + "자까지 적을 수 있습니다.");
        }
        if (LINK.matcher(text).find()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, "링크는 넣을 수 없습니다.");
        }
        return text;
    }

    /** The two choices as they are kept; 400 with every box that is wrong when they cannot be. */
    record Choices(String a, String b) {

        static Choices of(String typedA, String typedB) {
            var wrong = new LinkedHashMap<String, List<String>>();
            var choices = new Choices(cleanOr(typedA, "choiceA", wrong), cleanOr(typedB, "choiceB", wrong));
            if (!wrong.isEmpty()) {
                throw new InvalidFieldsException(wrong);
            }
            if (choices.a.equalsIgnoreCase(choices.b)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "choiceB", "서로 다른 둘을 적어 주세요.");
            }
            return choices;
        }

        private static String cleanOr(String typed, String field, Map<String, List<String>> wrong) {
            try {
                return clean(typed, field);
            } catch (BusinessException e) {
                wrong.putAll(e.getErrors());
                return "";
            }
        }
    }
}
