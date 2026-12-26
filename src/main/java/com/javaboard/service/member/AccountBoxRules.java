package com.javaboard.service.member;

import com.javaboard.dto.common.AccountRules;
import com.javaboard.dto.common.NicknameLook;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The rules of the account boxes as the page checks them when a box is left ({@code site-ui/box-check.js}), so that each
 * tells what is wrong, and the member app before it sends a sign-up ({@code AppSignupFormController}). The patterns work
 * in Java, JavaScript and Dart. {@link AccountRules} and {@link NicknameLengthLimit}
 * decide when the form is sent; {@code AccountBoxRulesTest} keeps the two alike. Templates use
 * {@code fragments/form :: boxRules(kind, box)}.
 */
@Component("accountBoxRules")
public class AccountBoxRules {

    /**
     * What the text must match, and the message when it does not. Rules with {@code missing} are told together: the
     * message, then what is missing of each.
     */
    public record BoxRule(String pattern, String message, String missing) {

        BoxRule(String pattern, String message) {
            this(pattern, message, null);
        }
    }

    private static final String PASSWORD_LACKS = "비밀번호에 더 필요한 것: ";
    private static final String EMAIL_PART = "[^\\s@.,;:()<>\"\\\\\\[\\]]+";
    private static final String EMAIL_PARTS = EMAIL_PART + "(\\." + EMAIL_PART + ")*";

    /** Capital letters are taken: usernames are stored in lower case. */
    private static final List<BoxRule> USERNAME = List.of(
            new BoxRule("^[A-Za-z0-9._-]*$", "아이디는 영문·숫자·점·밑줄·하이픈만 됩니다."),
            new BoxRule("^[A-Za-z0-9]", "아이디는 영문이나 숫자로 시작해야 합니다."),
            new BoxRule("^.{4,50}$", "아이디는 4~50자여야 합니다."));

    private static final List<BoxRule> PASSWORD = List.of(
            new BoxRule("^[\\x21-\\x7E]*$", "비밀번호는 공백 없이 영문·숫자·특수문자만 됩니다."),
            new BoxRule("^.{0,72}$", "비밀번호는 72자까지 됩니다."),
            new BoxRule("^.{8,}$", PASSWORD_LACKS, "8자 이상"),
            new BoxRule("[A-Za-z]", PASSWORD_LACKS, "영문"),
            new BoxRule("[0-9]", PASSWORD_LACKS, "숫자"),
            new BoxRule("[^A-Za-z0-9]", PASSWORD_LACKS, "특수문자"));

    private static final List<BoxRule> EMAIL = List.of(
            new BoxRule("^" + EMAIL_PARTS + "@" + EMAIL_PARTS + "$", AccountRules.EMAIL_MESSAGE),
            new BoxRule("^.{0,120}$", AccountRules.EMAIL_MESSAGE));

    private final NicknameLengthLimit nicknameLength;

    public AccountBoxRules(NicknameLengthLimit nicknameLength) {
        this.nicknameLength = nicknameLength;
    }

    /** The rules of a box of this kind, in the order they are told. */
    public List<BoxRule> of(String kind) {
        return switch (kind) {
            case "username" -> USERNAME;
            case "password" -> PASSWORD;
            case "nickname" -> nickname(nicknameLength.maxLength());
            case "email" -> EMAIL;
            default -> throw new IllegalArgumentException("No rules for a box of kind " + kind);
        };
    }

    /** What stands under a box of this kind before anything is typed, on the site and in the app's sign-up. */
    public String hint(String kind) {
        return switch (kind) {
            case "username" -> "영문 소문자·숫자·점·밑줄·하이픈, 4~50자";
            case "password" -> "8~72자, 영문·숫자·특수문자 포함";
            case "nickname" -> nicknameLength.hint();
            default -> throw new IllegalArgumentException("No hint for a box of kind " + kind);
        };
    }

    private List<BoxRule> nickname(int most) {
        return List.of(new BoxRule("^.{" + NicknameLengthLimit.MIN + "," + most + "}$", nicknameLength.tooLong(most)),
                new BoxRule("^[^" + NicknameLook.COMMAS + "]*$", NicknameLook.COMMA_MESSAGE),
                new BoxRule("^(?!.*\\S {2,}\\S)", NicknameLook.SPACES_MESSAGE));
    }
}
