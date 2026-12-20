package com.javaboard.security.password;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MigratedPasswordEncoderTest {

    private final MysqlPasswordHash mysql = new MysqlPasswordHash("UTF-8");
    private final MysqlOldPasswordHash mysqlOld = new MysqlOldPasswordHash("UTF-8");
    private final MigratedPasswordEncoder encoder = new MigratedPasswordEncoder(List.of(mysql, mysqlOld));

    @Test
    void newHashesAreBcryptOfCostTenWhileTheTestsCheaperOnesStillMatch() {
        assertThat(encoder.encode("secret-1")).startsWith("$2a$10$");
        var cheap = encoder.withStrength(4);
        assertThat(cheap.encode("secret-1")).startsWith("$2a$04$");
        assertThat(cheap.matches("secret-1", encoder.encode("secret-1"))).isTrue();
        assertThat(cheap.matches("secret-1", encoder.migrated("mysql", mysql.hash("secret-1")))).isTrue();
    }

    @Test
    void mysqlHashesAreWhatMysqlStored() {
        // SELECT PASSWORD('password') on MySQL 4.1+ and OLD_PASSWORD('password').
        assertThat(mysql.hash("password")).isEqualTo("*2470C0C06DEE42FD1618BB99005ADCA2EC9D1E19");
        assertThat(mysqlOld.hash("password")).isEqualTo("5d2e19393cc5ef67");
        assertThat(mysqlOld.hash("pass word")).isEqualTo(mysqlOld.hash("password"));
    }

    @Test
    void theCharsetOfTheOldSiteDecidesTheBytesOfAKoreanPassword() {
        var eucKr = new MysqlPasswordHash("EUC-KR");
        assertThat(eucKr.hash("비밀번호1")).isNotEqualTo(mysql.hash("비밀번호1"));
        assertThat(eucKr.hash("abc123")).isEqualTo(mysql.hash("abc123"));
    }

    @Test
    void aMovedHashMatchesItsPasswordOnlyAndAsksForAnUpgrade() {
        var stored = encoder.migrated("mysql", mysql.hash("secret-1"));

        assertThat(stored).startsWith("{mysql}$2").doesNotContain(mysql.hash("secret-1"));
        assertThat(encoder.matches("secret-1", stored)).isTrue();
        assertThat(encoder.matches("secret-2", stored)).isFalse();
        assertThat(encoder.upgradeEncoding(stored)).isTrue();

        var old = encoder.migrated("mysql-old", mysqlOld.hash("secret-1"));
        assertThat(encoder.matches("secret-1", old)).isTrue();
        assertThat(encoder.matches("secret-1", stored.replace("{mysql}", "{mysql-old}"))).isFalse();
    }

    @Test
    void plainBcryptStaysAsItIsAndAnUnknownKindNeverMatches() {
        var bcrypt = new BCryptPasswordEncoder().encode("secret-1");
        assertThat(encoder.matches("secret-1", bcrypt)).isTrue();
        assertThat(encoder.upgradeEncoding(bcrypt)).isFalse();
        assertThat(encoder.encode("secret-1")).startsWith("$2");
        // GnuBoard 4's bcrypt hashes start with $2y$, which Spring's bcrypt reads too.
        assertThat(encoder.matches("secret-1", bcrypt.replaceFirst("^\\$2a\\$", "\\$2y\\$"))).isTrue();

        assertThat(encoder.matches("secret-1", "{md5}" + bcrypt)).isFalse();
        assertThatThrownBy(() -> encoder.migrated("md5", "x")).isInstanceOf(IllegalArgumentException.class);
    }
}
