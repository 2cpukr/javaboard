package com.javaboard.controller.app.board;

import com.javaboard.security.SitePublicPages;
import com.javaboard.service.editor.EditorFeatures;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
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

    private final EditorFeatures features;

    public AppEditorPageController(EditorFeatures features) {
        this.features = features;
    }

    @GetMapping(value = PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String editor(Model model) {
        model.addAttribute("phoneTools", features.phoneTools());
        return "app/editor";
    }

    @Override
    public List<String> paths() {
        return List.of(PATH);
    }
}
