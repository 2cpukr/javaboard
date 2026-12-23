package com.javaboard.service.member;

import com.javaboard.repository.member.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

/**
 * The name a purged member keeps in place of their username, e.g. {@code 삭제된 회원$a1b2}: random, so it says
 * nothing about who they were, and unique (the username column is), so all their audit rows still read as one person.
 * A username typed at sign-up can never take this form (it has a space and a {@code $}).
 */
@Component
public class FormerMemberAlias {

    public static final String PREFIX = "삭제된 회원$";
    private static final String LETTERS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int TRIES_PER_LENGTH = 20;

    private final UserRepository users;
    private final RandomGenerator random;

    @Autowired
    public FormerMemberAlias(UserRepository users) {
        this(users, new SecureRandom());
    }

    FormerMemberAlias(UserRepository users, RandomGenerator random) {
        this.users = users;
        this.random = random;
    }

    /** A new alias no account has: four letters or digits, more once those run short. */
    public String next() {
        for (int length = 4; ; length++) {
            for (int i = 0; i < TRIES_PER_LENGTH; i++) {
                var alias = PREFIX + letters(length);
                if (!users.existsByUsername(alias)) {
                    return alias;
                }
            }
        }
    }

    public static boolean is(String username) {
        return username != null && username.startsWith(PREFIX);
    }

    /** A username as the log screens show it ({@link MemberMask#username}); an alias says nothing and stays as it is. */
    public static String masked(String username) {
        return is(username) ? username : MemberMask.username(username);
    }

    private String letters(int length) {
        var text = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            text.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        }
        return text.toString();
    }
}
