package com.javaboard.service.mcp;

import com.javaboard.service.block.RobotsTxt;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** llms.txt starts with the site's name; that is all its form asks for. */
class LlmsTxtLinesTest {

    @Test
    void takesATextThatStartsWithTheNameOrNone() {
        assertThat(LlmsTxt.normalize(LlmsTxt.DEFAULT)).hasValue(LlmsTxt.DEFAULT);
        assertThat(LlmsTxt.normalize("\r\n# 이름  \r\n\r\n소개")).hasValue("# 이름\n\n소개");
        assertThat(LlmsTxt.normalize(" ")).hasValue("");
        assertThat(LlmsTxt.normalize("소개만")).isEmpty();
        assertThat(LlmsTxt.normalize("## 작은 제목")).isEmpty();
        assertThat(LlmsTxt.normalize("# " + "가".repeat(RobotsTxt.MAX_LENGTH))).isEmpty();
    }
}
