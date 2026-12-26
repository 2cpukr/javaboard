package com.javaboard.db.migration;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.wordfilter.WordFilterList;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** V153 adds what the site shows in place of a name to the nickname words of sites that never changed them. */
class V153NicknameWordsTest {

    private static final String BEFORE = "admin\nadministrator\nwebmaster\nsysop\n관리자\n운영자\n운영진\n운영팀";

    @Test
    void onlyAListNeverChangedGetsTheNewWords() {
        assertThat(after("untouched", BEFORE)).isEqualTo(BEFORE + "\n탈퇴한 회원\n차단한 회원\n삭제된 회원")
                .isEqualTo(WordFilterList.NICKNAME.defaultWords());
        assertThat(after("changed", BEFORE + "\n사장")).isEqualTo(BEFORE + "\n사장");
    }

    private static String after(String name, String words) {
        var dataSource = new SingleConnectionDataSource(
                "jdbc:h2:mem:v153-" + name + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var flyway = Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .javaMigrations(new V5__Seed_admin_menu_permissions(new StorageTimeZone("Asia/Seoul")));
        flyway.target("152").load().migrate();
        jdbc.update("INSERT INTO site_settings (setting_key, setting_value) VALUES ('word_filter.nickname', ?)", words);
        flyway.target("153").load().migrate();
        return jdbc.queryForObject("SELECT setting_value FROM site_settings WHERE setting_key = 'word_filter.nickname'", String.class);
    }
}
