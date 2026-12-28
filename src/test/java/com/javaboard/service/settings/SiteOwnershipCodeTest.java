package com.javaboard.service.settings;

import com.javaboard.service.settings.SiteOwnership.Engine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The code found in what an administrator pastes: the search engine's own tag or the code, never another engine's. */
class SiteOwnershipCodeTest {

    private static final String NAVER = "0123456789abcdef0123456789abcdef01234567";
    private static final String GOOGLE = "AbCdEf-0123456789_abcdefghijklmnopqrstuvwxy";

    @Test
    void takesTheCodeFromTheTagOrByItself() {
        assertThat(Engine.NAVER.code("<meta name=\"naver-site-verification\" content=\"" + NAVER + "\" />")).hasValue(NAVER);
        assertThat(Engine.NAVER.code(" <META content='" + NAVER + "' name='naver-site-verification'>\n")).hasValue(NAVER);
        assertThat(Engine.NAVER.code(" " + NAVER + " ")).hasValue(NAVER);
        assertThat(Engine.GOOGLE.code("google-site-verification=" + GOOGLE)).hasValue(GOOGLE);
        assertThat(Engine.GOOGLE.code("<meta name=\"naver-site-verification\" content=\"" + NAVER + "\">\n"
                + "<meta name=\"google-site-verification\" content=\"" + GOOGLE + "\">")).hasValue(GOOGLE);
        assertThat(Engine.GOOGLE.code("  ")).hasValue("");
    }

    @Test
    void refusesWhatHasNoCodeOfItsOwn() {
        assertThat(Engine.GOOGLE.code("<meta name=\"naver-site-verification\" content=\"" + NAVER + "\">")).isEmpty();
        assertThat(Engine.NAVER.code("<meta name=\"naver-site-verification\" content=\"&quot;><script>alert(1)</script>\">")).isEmpty();
        assertThat(Engine.NAVER.code("naver0123abcd.html")).isEmpty();
        assertThat(Engine.NAVER.code("확인 코드")).isEmpty();
    }
}
