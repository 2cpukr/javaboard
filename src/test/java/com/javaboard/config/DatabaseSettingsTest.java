package com.javaboard.config;

import com.javaboard.JavaboardApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** With no database set the site does not start on an empty one; it stops and says what to set. */
@ExtendWith(OutputCaptureExtension.class)
class DatabaseSettingsTest {

    @Test
    void aMissingOrBlankAddressIsRefusedAndASetOneIsNot() {
        var environment = new MockEnvironment();
        assertThatThrownBy(() -> DatabaseSettings.check(environment)).isInstanceOf(DatabaseSettings.MissingException.class);
        environment.setProperty("spring.datasource.url", " ");
        assertThatThrownBy(() -> DatabaseSettings.check(environment)).isInstanceOf(DatabaseSettings.MissingException.class);
        environment.setProperty("spring.datasource.url", "jdbc:postgresql://db/app");
        assertThatCode(() -> DatabaseSettings.check(environment)).doesNotThrowAnyException();
    }

    @Test
    void theSiteStopsAndSaysWhatToSet(CapturedOutput output) {
        // As a server that lost its settings: the address is there but empty.
        assertThatThrownBy(() -> JavaboardApplication.application().run("--spring.datasource.url=", "--server.port=-1"))
                .isInstanceOf(DatabaseSettings.MissingException.class);
        assertThat(output).contains("SPRING_DATASOURCE_URL", "INSTALL.md").doesNotContain("\tat com.javaboard");
    }
}
