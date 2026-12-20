package com.javaboard.security.password;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The site's password encoder: bcrypt, which also checks the bcrypt-wrapped hashes of members moved from another board
 * program ({@link MigratedPasswordHash}: {@code {id}} + bcrypt(old hash)). A moved hash asks for an upgrade, so the
 * first successful sign-in stores a plain bcrypt hash of the password ({@code DaoAuthenticationProvider} with
 * {@link MigratedPasswordUpgrade}); a changed password is plain bcrypt anyway. A prefix of an unknown kind never
 * matches.
 */
public class MigratedPasswordEncoder implements PasswordEncoder {

    private static final Pattern PREFIXED = Pattern.compile("\\{([a-z0-9-]{1,30})}(.+)", Pattern.DOTALL);
    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,30}");

    /** bcrypt's cost (2^10 rounds), what every new hash is made with. */
    public static final int STRENGTH = 10;

    private final BCryptPasswordEncoder bcrypt;
    private final Map<String, MigratedPasswordHash> kinds;

    public MigratedPasswordEncoder(List<MigratedPasswordHash> kinds) {
        this(kinds, STRENGTH);
    }

    private MigratedPasswordEncoder(List<MigratedPasswordHash> kinds, int strength) {
        this.bcrypt = new BCryptPasswordEncoder(strength);
        kinds.forEach(kind -> {
            if (!ID.matcher(kind.id()).matches()) {
                throw new IllegalStateException("Migrated password kind ids are lower-case letters, digits and '-': "
                        + kind.id());
            }
        });
        this.kinds = kinds.stream().collect(Collectors.toUnmodifiableMap(MigratedPasswordHash::id, Function.identity()));
    }

    /**
     * The same encoder making cheaper hashes; for tests only, which sign in hundreds of times (a hash of any cost still
     * matches, since bcrypt reads the cost from the hash).
     */
    public MigratedPasswordEncoder withStrength(int strength) {
        return new MigratedPasswordEncoder(List.copyOf(kinds.values()), strength);
    }

    @Override
    public String encode(CharSequence rawPassword) {
        return bcrypt.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        var prefixed = PREFIXED.matcher(encodedPassword);
        if (!prefixed.matches()) {
            return bcrypt.matches(rawPassword, encodedPassword);
        }
        var kind = kinds.get(prefixed.group(1));
        return kind != null && bcrypt.matches(kind.hash(rawPassword), prefixed.group(2));
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return encodedPassword != null && encodedPassword.startsWith("{");
    }

    /**
     * What to store for a member moved with the old program's hash {@code oldHash} of kind {@code id} (a data importer
     * calls this; the old hash is not stored as it is).
     *
     * @throws IllegalArgumentException when no {@link MigratedPasswordHash} bean has that id
     */
    public String migrated(String id, String oldHash) {
        if (!kinds.containsKey(id)) {
            throw new IllegalArgumentException("Unknown migrated password kind: " + id);
        }
        return "{" + id + "}" + bcrypt.encode(oldHash);
    }
}
