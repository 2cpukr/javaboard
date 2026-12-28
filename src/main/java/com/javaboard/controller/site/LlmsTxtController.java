package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import com.javaboard.service.block.LlmsTxt;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * {@code /llms.txt}, what the site tells AI services about itself ({@link LlmsTxt}), open to everyone. Unlike
 * robots.txt it is closed to the robots administrators blocked, as every page is.
 */
@Hidden
@RestController
public class LlmsTxtController implements SitePublicPages {

    private static final String PATH = "/llms.txt";

    private final LlmsTxt llmsTxt;

    public LlmsTxtController(LlmsTxt llmsTxt) {
        this.llmsTxt = llmsTxt;
    }

    @GetMapping(PATH)
    public ResponseEntity<String> llmsTxt() {
        return PlainTextFile.ifWritten(llmsTxt.text());
    }

    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
