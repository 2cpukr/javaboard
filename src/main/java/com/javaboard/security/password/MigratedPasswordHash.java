package com.javaboard.security.password;

/**
 * A password hash of another board program, for members moved from it (e.g. GnuBoard's MySQL {@code PASSWORD()}).
 * A moved member's {@code users.password_hash} is {@code {id}} followed by a bcrypt hash of this old hash, so the old
 * hash itself is never stored; signing in computes the old hash of the typed password, checks it against that bcrypt
 * hash and, when it matches, stores a plain bcrypt hash of the password ({@link MigratedPasswordEncoder}).
 * <p>
 * A bean of this type adds a kind: the core ships MySQL's {@code PASSWORD()} ({@code mysql}) and {@code OLD_PASSWORD()}
 * ({@code mysql-old}); a site repository adds others as beans of its own.
 */
public interface MigratedPasswordHash {

    /** The kind's name in the stored prefix ({@code {id}}): lower-case letters, digits and {@code -}. */
    String id();

    /** The old program's hash of {@code rawPassword}, exactly as the old database stored it. */
    String hash(CharSequence rawPassword);
}
