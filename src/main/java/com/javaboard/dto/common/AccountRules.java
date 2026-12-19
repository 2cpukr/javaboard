package com.javaboard.dto.common;

import java.util.Locale;

/**
 * Username, password, nickname and email rules (and input normalization) shared by every request that creates an account or sets a password
 * (administrators and members), for use in {@code @Pattern}.
 */
public final class AccountRules {

    public static final String USERNAME_PATTERN = "^[a-z0-9][a-z0-9._-]{3,49}$";
    public static final String USERNAME_MESSAGE =
            "아이디는 영문 소문자 또는 숫자로 시작하고, 영문 소문자·숫자·점·밑줄·하이픈으로 4~50자여야 합니다.";

    /** 8–72 printable ASCII characters without spaces (BCrypt reads 72 bytes), with a letter, a digit and a symbol. */
    public static final String PASSWORD_PATTERN =
            "^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[\\x21-\\x2F\\x3A-\\x40\\x5B-\\x60\\x7B-\\x7E])[\\x21-\\x7E]{8,72}$";
    public static final String PASSWORD_MESSAGE = "비밀번호는 공백 없이 8~72자로, 영문·숫자·특수문자를 각각 1자 이상 포함해야 합니다.";

    public static final String NICKNAME_MESSAGE = "닉네임은 2자 이상, 정해진 글자 수 이하여야 합니다.";
    public static final String EMAIL_MESSAGE = "올바른 이메일 형식이 아닙니다.";
    public static final String PASSWORD_CONFIRM_MESSAGE = "비밀번호 확인이 일치하지 않습니다.";

    private AccountRules() {
    }

    /** Usernames are stored trimmed and in lower case. */
    public static String normalizeUsername(String username) {
        return username == null ? null : username.strip().toLowerCase(Locale.ROOT);
    }

    /** Emails are stored trimmed and in lower case. */
    public static String normalizeEmail(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    public static String normalizeNickname(String nickname) {
        return nickname == null ? null : nickname.strip();
    }

    /** An empty form field means "not given" (e.g. no new password). */
    public static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
