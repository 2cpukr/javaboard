package com.javaboard.controller.collection;

import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.collection.CollectionEditor;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.theme.ImportedTheme;
import com.javaboard.service.collection.theme.ThemeImport;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * The tab "꾸미기" of 마이페이지 "내 글 모음": the member's collection's style, colours, logo, banner and footer, each saved by
 * itself, beside a preview.
 */
@SitePage
@RequestMapping(MyCollectionPage.PATH)
public class MyCollectionLookController {

    private static final String PAGE = "redirect:" + MyCollectionPage.PATH + "/look";

    private final MyCollectionPage page;
    private final CollectionEditor editor;
    private final CollectionImages images;
    private final CollectionFooters footers;
    private final ThemeImport themes;

    public MyCollectionLookController(MyCollectionPage page, CollectionEditor editor, CollectionImages images,
                                      CollectionFooters footers, ThemeImport themes) {
        this.page = page;
        this.editor = editor;
        this.images = images;
        this.footers = footers;
        this.themes = themes;
    }

    @GetMapping("/look")
    public String look(@AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        return page.look(principal.getUserId(), null, authentication, model);
    }

    @PostMapping("/style")
    public String style(@RequestParam CollectionStyle style, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                        RedirectAttributes flash) {
        editor.changeStyle(principal.getUserId(), style);
        return saved(flash, "스타일을 바꿨습니다.", "style");
    }

    @PostMapping("/theme")
    public String theme(@RequestParam(defaultValue = "") String theme,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        if ("imported".equals(theme)) {
            // The colours in use already, sent back by the page's button.
            return PAGE + "#theme";
        }
        editor.changeTheme(principal.getUserId(), theme);
        return saved(flash, "색을 바꿨습니다.", "theme");
    }

    /** The colours of a theme's address, shown to choose from; nothing is saved yet. */
    @PostMapping("/theme/address")
    public String themeAddress(@RequestParam(defaultValue = "") String url,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("themeUrl", url);
        return imported(principal, flash, () -> themes.fromAddress(url));
    }

    @PostMapping("/theme/code")
    public String themeCode(@RequestParam(defaultValue = "") String code,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("codeOpen", true);
        return imported(principal, flash, () -> themes.fromCode(code));
    }

    private String imported(DatabaseUserPrincipal principal, RedirectAttributes flash, Supplier<ImportedTheme> theme) {
        // The preview is the collection's own page, so there must be one.
        editor.prepare(principal.getUserId());
        try {
            flash.addFlashAttribute("imported", theme.get());
        } catch (BusinessException e) {
            flash.addFlashAttribute("themeProblem", e.getMessage());
            flash.addFlashAttribute("codeOpen", true);
        }
        return PAGE + "#theme-import";
    }

    @PostMapping("/theme/colors")
    public String themeColors(@RequestParam(defaultValue = "") String colors,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        editor.changeColors(principal.getUserId(), colors);
        return saved(flash, "가져온 테마 색을 저장했습니다.", "theme");
    }

    @PostMapping("/pictures/{kind}")
    public String picture(@PathVariable String kind, @RequestParam(required = false) MultipartFile file,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        var of = kind(kind);
        try {
            images.replace(principal.getUserId(), of, file);
        } catch (BusinessException e) {
            flash.addFlashAttribute(kind + "Problem", e.getMessage());
            return PAGE + "#" + kind;
        }
        return saved(flash, "그림을 바꿨습니다.", kind);
    }

    @PostMapping("/pictures/{kind}/delete")
    public String removePicture(@PathVariable String kind, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                RedirectAttributes flash) {
        images.remove(principal.getUserId(), kind(kind));
        return saved(flash, "그림을 뺐습니다.", kind);
    }

    private static PostCollectionImage.Kind kind(String name) {
        return switch (name) {
            case "logo" -> PostCollectionImage.Kind.LOGO;
            case "banner" -> PostCollectionImage.Kind.BANNER;
            default -> throw CollectionSwitch.missing();
        };
    }

    /** Saves the footer; a refused one stays in the editor with the reason. */
    @PostMapping("/footer")
    public String footer(@ModelAttribute CollectionFooterForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         Authentication authentication, Model model, RedirectAttributes flash) {
        try {
            footers.save(principal.getUserId(), form);
        } catch (BusinessException e) {
            if (!"content".equals(e.getField())) {
                throw e;
            }
            model.addAttribute("footerProblem", e.getMessage());
            return page.look(principal.getUserId(), form, authentication, model);
        }
        return saved(flash, "꼬리말을 저장했습니다.", "footer");
    }

    private static String saved(RedirectAttributes flash, String message, String box) {
        flash.addFlashAttribute("saved", message);
        return PAGE + "#" + box;
    }
}
