package com.javaboard.db.migration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A site that saved its editor features gets the table, highlight, check list and fold switched on once. */
class V94EditorTableAndExtrasTest {

    @Test
    void theNewFeaturesAreAddedToTheSavedList() {
        assertThat(V94__Editor_table_and_extras.migrated("bold\nimage\n")).isEqualTo("bold\nimage\ntable\nhighlight\ntaskList\ndetails");
        assertThat(V94__Editor_table_and_extras.migrated("table\nbold")).isEqualTo("table\nbold\nhighlight\ntaskList\ndetails");
        assertThat(V94__Editor_table_and_extras.migrated("")).isEqualTo("table\nhighlight\ntaskList\ndetails");
    }
}
