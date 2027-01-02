package com.javaboard.service.memberbio;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.BioDocuments;
import com.javaboard.service.member.MemberBioSwitch;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.wordfilter.WordFilterList;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Profile texts (자기소개) written in the web editor instead of as plain text (MemberBioTest). Usernames start with "biodoc-". */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EditorBioDocumentsTest extends BoardWebTest {

    @Autowired private SettingCache settingCache;
    @Autowired private BioDocuments documents;

    @BeforeAll
    void seed() {
        members(Map.of("biodoc-writer", "꾸민소개글쓴이", "biodoc-reader", "꾸민소개독자"));
        setting(MemberBioSwitch.KEY, "true");
    }

    @AfterAll
    void switchOff() {
        setting(MemberBioSwitch.KEY, "false");
    }

    private void setting(String key, String value) {
        assertThat(jdbcTemplate.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", value, key)).isEqualTo(1);
        settingCache.onSaved(new SiteSettingChangedEvent(key));
    }

    /** Written in the web editor: a few tools only, made into HTML by the site, its words kept as the text. */
    @Test
    void aProfileWrittenInTheWebEditorIsShownFormatted() throws Exception {
        var writer = confirmedMember("biodoc-writer");
        var mine = page(writer, "/my/profile");
        assertThat(mine).contains("name=\"bioFormat\" value=\"RICH\"", "data-features=\"");
        assertThat(mine.split("data-features=\"")[1].split("\"")[0].split(",")).as("its tools")
                .containsExactlyInAnyOrder("bold", "bulletList", "highlight", "textColor", "link");
        var doc = """
                {"type":"doc","content":[
                {"type":"heading","attrs":{"level":2},"content":[{"type":"text","text":"제목"}]},
                {"type":"paragraph","content":[{"type":"text","text":"굵게 <b>","marks":[{"type":"bold"}]},
                {"type":"text","text":" 블로그","marks":[{"type":"link","attrs":{"href":"https://example.com/blog"}}]},
                {"type":"text","text":" 나쁜","marks":[{"type":"link","attrs":{"href":"javascript:alert(1)"}}]}]},
                {"type":"bulletList","content":[{"type":"listItem","content":[{"type":"paragraph","content":[{"type":"text","text":"하나"}]}]}]}]}""";
        try {
            var saved = submitForm(writer, "/my/profile", "/my/bio", Map.of("content", "브라우저가 보낸 글자", "contentDoc", doc, "open", "true"));
            assertThat(location(saved)).isEqualTo("/my/profile?saved");
            assertThat(content()).as("the document's own words").contains("굵게 <b> 블로그", "하나").doesNotContain("브라우저가");
            var html = (String) JsonPath.read(popup(), "$.html");
            assertThat(html).contains("<strong>굵게 &lt;b&gt;</strong>", "href=\"https://example.com/blog\"", "nofollow", "<ul>")
                    .doesNotContain("<h2", "<h3", "javascript:", "<b>");
            assertThat(page(writer, "/my/profile")).contains("value=\"RICH\" checked");

            // Written again as plain text, its formatting is gone.
            submitForm(writer, "/my/profile", "/my/bio", Map.of("content", "글자만", "open", "true"));
            assertThat((String) JsonPath.read(popup(), "$.html")).isNull();
            List<String> parts = JsonPath.read(popup(), "$.parts[*].text");
            assertThat(parts).containsExactly("글자만");

            // An editor with nothing in it is no profile.
            submitForm(writer, "/my/profile", "/my/bio", Map.of("content", "", "contentDoc", "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\"}]}", "open", "true"));
            assertThat(content()).isEmpty();
            assertThat((String) JsonPath.read(popup(), "$.html")).isNull();
        } finally {
            submitForm(writer, "/my/profile", "/my/bio", Map.of("content", ""));
        }
    }

    /** The plain text's rules hold for the document, which is sent apart from its words; refused, it is still in the editor. */
    @Test
    void theWebEditorFollowsTheRulesOfPlainText() throws Exception {
        var writer = confirmedMember("biodoc-writer");
        var tooLong = submitForm(writer, "/my/profile", "/my/bio", Map.of("edit", "bio", "content", "짧음", "contentDoc", paragraph("가".repeat(201), null)));
        assertThat(tooLong.statusCode()).isEqualTo(200);
        assertThat(tooLong.body()).contains("자기소개는 200자 이하로 입력하세요. 지금 201자입니다.", "value=\"RICH\" checked", "가".repeat(201));

        var words = jdbcTemplate.queryForList("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, WordFilterList.CONTENT.settingKey());
        assertThat(words).as("the banned words").hasSize(1);
        words("bannedplace");
        try {
            for (var doc : List.of(paragraph("bannedplace", null), paragraph("블로그", "https://bannedplace.example.com/"))) {
                var refused = submitForm(writer, "/my/profile", "/my/bio", Map.of("edit", "bio", "content", "블로그", "contentDoc", doc));
                assertThat(refused.statusCode()).isEqualTo(200);
                assertThat(refused.body()).contains("id=\"bio-content-error\"", "금지어");
            }
        } finally {
            words(words.getFirst());
        }
    }

    private static String paragraph(String text, String href) {
        var marks = href == null ? "" : ",\"marks\":[{\"type\":\"link\",\"attrs\":{\"href\":\"" + href + "\"}}]";
        return "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"" + text + "\"" + marks + "}]}]}";
    }

    private void words(String content) {
        setting(WordFilterList.CONTENT.settingKey(), content);
    }

    private String key() {
        return jdbcTemplate.queryForObject("SELECT public_id FROM users WHERE username = 'biodoc-writer'", String.class);
    }

    private String popup() throws Exception {
        return getJson(confirmedMember("biodoc-reader"), "/members/" + key() + "/profile").body();
    }

    private String content() {
        return jdbcTemplate.queryForObject("SELECT content FROM member_bios WHERE user_id = ?", String.class, userId("biodoc-writer"));
    }

    /** What administrators see and search: the addresses a link hides are beside the words. */
    @Test
    void theAddressesBehindLinksAreShownToAdministrators() {
        assertThat(documents.words("블로그", paragraph("블로그", "https://example.com/hidden"))).isEqualTo("블로그\nhttps://example.com/hidden");
        assertThat(documents.words("블로그", null)).isEqualTo("블로그");
    }

    @Test
    void aHugeDocumentOfAFewWordsIsRefused() {
        assertThatThrownBy(() -> documents.check(paragraph("글", "https://example.com/" + "a".repeat(100_000)))).isInstanceOf(BusinessException.class);
    }
}
