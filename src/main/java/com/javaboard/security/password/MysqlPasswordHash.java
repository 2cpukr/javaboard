package com.javaboard.security.password;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * MySQL 4.1+ {@code PASSWORD()}: {@code *} and the upper-case hex of SHA-1(SHA-1(password)), 41 characters. Old
 * GnuBoard 4/5 sites stored this before they moved to bcrypt. The password's bytes are those of the old site's
 * database connection ({@code javaboard.password.migrated-charset}, e.g. {@code EUC-KR} for an old Korean site).
 */
@Component
public class MysqlPasswordHash implements MigratedPasswordHash {

    private final Charset charset;

    public MysqlPasswordHash(@Value("${javaboard.password.migrated-charset:UTF-8}") String charset) {
        this.charset = Charset.forName(charset);
    }

    @Override
    public String id() {
        return "mysql";
    }

    @Override
    public String hash(CharSequence rawPassword) {
        try {
            var sha1 = MessageDigest.getInstance("SHA-1");
            var once = sha1.digest(rawPassword.toString().getBytes(charset));
            return "*" + HexFormat.of().withUpperCase().formatHex(sha1.digest(once));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
