package com.javaboard.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StaticAssetLinksTest {

    @Test
    void onlyLinksToFilesAreLookedUp() {
        assertThat(StaticAssetLinks.isFileLink("/site-ui/site.css")).isTrue();
        assertThat(StaticAssetLinks.isFileLink("/admin/admin.js?v=1")).isTrue();
        assertThat(StaticAssetLinks.isFileLink("/favicon.ico")).isTrue();
        assertThat(StaticAssetLinks.isFileLink("/boards/free/123")).isFalse();
        assertThat(StaticAssetLinks.isFileLink("/boards/free/123?q=a.b")).isFalse();
        assertThat(StaticAssetLinks.isFileLink("/search?q=x.css")).isFalse();
        assertThat(StaticAssetLinks.isFileLink("/boards/free/123#comment-4")).isFalse();
        assertThat(StaticAssetLinks.isFileLink("/v1.2/boards")).isFalse();
        assertThat(StaticAssetLinks.isFileLink("/")).isFalse();
        assertThat(StaticAssetLinks.isFileLink("/files.")).isFalse();
    }
}
