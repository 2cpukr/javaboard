package com.javaboard.service.member.signin;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserAgentSummaryTest {

    @Test
    void namesTheCommonBrowsersAndSystems() {
        assertThat(UserAgentSummary.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                + "Chrome/131.0.0.0 Safari/537.36")).isEqualTo("Chrome · Windows");
        assertThat(UserAgentSummary.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                + "Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0")).isEqualTo("Edge · Windows");
        assertThat(UserAgentSummary.of("Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 "
                + "(KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1")).isEqualTo("Safari · iPhone");
        assertThat(UserAgentSummary.of("Mozilla/5.0 (Linux; Android 14; SM-S921N) AppleWebKit/537.36 (KHTML, like Gecko) "
                + "SamsungBrowser/26.0 Chrome/122.0.0.0 Mobile Safari/537.36")).isEqualTo("삼성 인터넷 · Android");
        assertThat(UserAgentSummary.of("Mozilla/5.0 (Macintosh; Intel Mac OS X 14.1; rv:133.0) Gecko/20100101 Firefox/133.0"))
                .isEqualTo("Firefox · macOS");
        assertThat(UserAgentSummary.of("Dart/3.6 (dart:io)")).isEqualTo("javaboard 앱");
    }

    @Test
    void unknownOrMissingAgentsGetAPlainName() {
        assertThat(UserAgentSummary.of(null)).isEqualTo("알 수 없음");
        assertThat(UserAgentSummary.of(" ")).isEqualTo("알 수 없음");
        assertThat(UserAgentSummary.of("SomeBot/1.0")).isEqualTo("기타");
    }
}
