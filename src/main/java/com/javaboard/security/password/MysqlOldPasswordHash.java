package com.javaboard.security.password;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.Charset;
import java.util.Locale;

/**
 * MySQL 3.23–4.0 {@code PASSWORD()} (later {@code OLD_PASSWORD()}): 16 hex characters. Very old GnuBoard 4 sites still
 * hold it for members who have not signed in since. Spaces and tabs are skipped, as MySQL did. The password's bytes are
 * those of the old site's database connection ({@code javaboard.password.migrated-charset}).
 */
@Component
public class MysqlOldPasswordHash implements MigratedPasswordHash {

    private static final long MASK = 0xFFFFFFFFL;

    private final Charset charset;

    public MysqlOldPasswordHash(@Value("${javaboard.password.migrated-charset:UTF-8}") String charset) {
        this.charset = Charset.forName(charset);
    }

    @Override
    public String id() {
        return "mysql-old";
    }

    @Override
    public String hash(CharSequence rawPassword) {
        long nr = 1345345333L;
        long add = 7;
        long nr2 = 0x12345671L;
        for (byte b : rawPassword.toString().getBytes(charset)) {
            int c = b & 0xFF;
            if (c == ' ' || c == '\t') {
                continue;
            }
            nr = (nr ^ ((((nr & 63) + add) * c) + (nr << 8))) & MASK;
            nr2 = (nr2 + (((nr2 << 8) & MASK) ^ nr)) & MASK;
            add = (add + c) & MASK;
        }
        return String.format(Locale.ROOT, "%08x%08x", nr & 0x7FFFFFFFL, nr2 & 0x7FFFFFFFL);
    }
}
