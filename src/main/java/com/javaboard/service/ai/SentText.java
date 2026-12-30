package com.javaboard.service.ai;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Members' words on their way to an AI outside: personal data that has a shape of its own is only marked as having been
 * there. Names, and whatever else only a reader would recognise, are not found.
 *
 * <p>Prices, sizes, dates and model numbers stay: what looks like either is personal only with a word beside it that says
 * so ("계좌", "여권") or in a grouping goods do not have.
 */
public final class SentText {

    /** What to read beyond the length wanted of a cut text, for {@link #opening}. */
    public static final int MARGIN = 60;

    private record Kind(Pattern shape, String mark) {
    }

    private static Kind kind(String shape, String mark) {
        return new Kind(Pattern.compile(shape), mark);
    }

    private static final Pattern INVISIBLE = Pattern.compile("[\\u00AD\\u200B-\\u200F\\u2060\\uFEFF]");
    private static final String BANK = "(?:은행|뱅크|농협|국민|신한|우리|하나|기업|수협|신협|새마을금고|우체국|계좌(?:번호)?|입금)";
    /** A digit as written to slip past a filter: 공일공, O1O. */
    private static final String ZERO = "[0oO공영]";
    private static final String DIGIT = "[0-9oOlI공영일이삼사오육륙칠팔구]";
    private static final String BETWEEN = "[^0-9A-Za-z가-힣]{0,3}";
    private static final String PLACE = "(?<=[가-힣](?:시|군|구|읍|면)\\s{1,2})";
    private static final String ROOM = "(?:\\s?[,(]?\\s?[가-힣A-Za-z0-9]{1,15}(?:아파트|빌딩|빌라|오피스텔|타워|맨션)\\)?)?(?:\\s?,?\\s?\\d{1,4}동)?(?:\\s?,?\\s?\\d{1,4}(?:호|층))?";
    private static final String NOT_AN_AMOUNT = "(?![\\d,.]*\\s?(?:[만천백억원개대장]|[TGM]B|테라|기가))";

    /** In this order: a longer number is not to be taken for a shorter one inside it. */
    private static final List<Kind> KINDS = List.of(
            kind("[\\w.+-]{1,64}\\s?(?:@|\\(\\s?at\\s?\\)|\\[\\s?at\\s?]|골뱅이)\\s?[A-Za-z0-9-]{1,63}(?:\\s?(?:\\.|점|닷)\\s?[A-Za-z]{2,10}){1,3}"
                    + "|[\\w.+-]{1,64}\\s?(?:@|골뱅이)\\s?(?:naver|gmail|daum|hanmail|kakao|nate|네이버|지메일|다음|한메일|네이트)", "(이메일)"),
            kind("(?i)(?:https?://)?open\\.kakao\\.com/\\S+|(?<=(?:카톡|카카오톡|텔레그램|텔레)\\s{0,2}(?:아이디|id)?\\s{0,2}[:=]?\\s{0,2})@?[a-z][\\w.-]{3,30}", "(메신저 아이디)"),
            kind("(?<!\\d)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])\\s?-?\\s?[1-8]\\d{6}(?!\\d)", "(주민등록번호)"),
            kind("(?<![\\d-])\\d{4}([- ])\\d{4}\\1\\d{4}\\1\\d{4}(?![\\d-])|(?<!\\d)[3-69]\\d{15}(?!\\d)", "(카드번호)"),
            kind("(?<![\\d-])\\d{2}-\\d{2}-\\d{6}-\\d{2}(?![\\d-])", "(면허번호)"),
            kind("(?<=여권.{0,10})(?<![A-Za-z])[A-Z]\\d{3}[A-Z0-9]\\d{4}(?!\\d)", "(여권번호)"),
            kind("(?<!\\d)(?:(?:\\+?82[-. ]?)?0?1[016789][-. ]?\\d{3,4}[-. ]?\\d{4}"
                    + "|0\\d{1,2}[-. )]{1,2}\\d{3,4}[-. ]\\d{4}|050\\d[-. ]?\\d{3,4}[-. ]?\\d{4}|1[5-9]\\d{2}-\\d{4})(?!\\d)"
                    + "|(?<![\\w-])0(?:2|[3-6][1-5]|70)\\d{7,8}(?![\\w-])"
                    + "|(?<=(?:연락처|전화|핸드폰|휴대폰|폰번호|문자)[^\\d\\n]{0,8})\\d{4}[-. ]\\d{4}(?!\\d)", "(전화번호)"),
            kind("(?<![0-9A-Za-z])" + ZERO + BETWEEN + "[1lI일]" + BETWEEN + ZERO + "(?:" + BETWEEN + DIGIT + "){8}(?![0-9A-Za-z])", "(전화번호)"),
            kind("(?<=" + BANK + "[^\\d\\n]{0,15})\\d(?:[- ]?\\d){9,15}(?![\\d-])", "(계좌번호)"),
            kind("(?<![\\w-])(?=(?:\\d-?){10,14}(?![\\w-]))\\d{2,6}-\\d{2,6}-\\d{2,8}(?:-\\d{1,3})?", "(계좌번호)"),
            kind("(?<=(?<![가-힣])(?:성명|이름|예금주|입금자|수령인|받는\\s?(?:분|사람))\\s?[:=]\\s?)[가-힣]{2,4}(?![가-힣])"
                    + "|(?<=예금주 )[가-힣]{2,4}(?![가-힣])", "(이름)"),
            kind(PLACE + "(?:[가-힣]{1,6}(?:읍|면)\\s)?[가-힣0-9]{1,12}(?:로|길)\\s?(?:\\d{1,4}번?길\\s?)?\\d{1,4}(?:-\\d{1,4})?" + NOT_AN_AMOUNT + ROOM
                    + "|" + PLACE + "[가-힣]{1,6}\\d{0,2}(?:동|리|가)\\s(?:산\\s?)?\\d{1,4}(?:-\\d{1,4})?(?:번지)?" + NOT_AN_AMOUNT + ROOM
                    + "|(?<![\\d.,])\\d{1,4}동\\s?\\d{1,4}호", "(자세한 주소)"));

    private SentText() {
    }

    public static String withoutPersonalData(String text) {
        // Full-width and circled digits become plain ones, so that one set of shapes finds them.
        var left = INVISIBLE.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("");
        for (var kind : KINDS) {
            left = kind.shape().matcher(left).replaceAll(kind.mark());
        }
        return left;
    }

    /**
     * How a text begins, {@code length} characters at most, without personal data. Read {@link #MARGIN} more of a long one:
     * a number cut in two is not found, so what may be such a half is left out.
     */
    public static String opening(String text, int length) {
        var left = withoutPersonalData(text);
        int whole = text.length() < length + MARGIN ? left.length() : left.length() - MARGIN;
        return left.substring(0, Math.max(0, Math.min(length, whole)));
    }
}
