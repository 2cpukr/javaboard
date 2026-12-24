package com.javaboard.db.migration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A site that saved its editor features gets TikTok videos switched on once. */
class V133EditorTiktokTest {

    @Test
    void tiktokIsAddedToTheSavedList() {
        assertThat(V133__Editor_tiktok.migrated("bold\nyoutube\n")).isEqualTo("bold\nyoutube\ntiktok");
        assertThat(V133__Editor_tiktok.migrated("tiktok\nbold")).isEqualTo("tiktok\nbold");
        assertThat(V133__Editor_tiktok.migrated("")).isEqualTo("tiktok");
        assertThat(V133__Editor_tiktok.migrated(null)).isEqualTo("tiktok");
    }
}
