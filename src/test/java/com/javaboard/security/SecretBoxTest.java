package com.javaboard.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A sealed secret opens only with the same master, purpose and owner, and a changed one not at all. */
class SecretBoxTest {

    private static final byte[] MASTER = "a master for the test".getBytes();

    private final SecretBox box = new SecretBox(MASTER, "one");

    @Test
    void onlyTheSameKeyAndOwnerOpenIt() {
        var sealed = box.seal("7", "비밀");
        assertThat(sealed).startsWith(SecretBox.VERSION).isNotEqualTo(box.seal("7", "비밀"));
        assertThat(new SecretBox(MASTER, "one").open("7", sealed)).isEqualTo("비밀");
        refused(box, "8", sealed);
        refused(new SecretBox(MASTER, "two"), "7", sealed);
        refused(new SecretBox("another".getBytes(), "one"), "7", sealed);
    }

    @Test
    void whatIsNotSealedIsRefused() {
        for (var stored : new String[]{null, "", "plain", "v1:", "v1:AAAA", "v1:not base64"}) {
            refused(box, "7", stored);
        }
    }

    private static void refused(SecretBox box, String boundTo, String stored) {
        assertThatThrownBy(() -> box.open(boundTo, stored)).isInstanceOf(IllegalStateException.class).hasMessageNotContaining("plain");
    }
}
