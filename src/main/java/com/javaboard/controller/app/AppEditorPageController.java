package com.javaboard.controller.app;

import com.javaboard.security.SitePublicPages;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * The web editor as a page of its own, which the member app opens in a web view to write a post's text. Open to
 * everyone because it holds nothing: the app gives it the tools and the document ({@link AppEditorController}), and
 * uploads pictures and saves the post itself with its token, which never enters the page.
 */
@Hidden
@Controller
public class AppEditorPageController implements SitePublicPages {

    public static final String PATH = "/app/editor";

    @GetMapping(value = PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String editor() {
        return "app/editor";
    }

    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
