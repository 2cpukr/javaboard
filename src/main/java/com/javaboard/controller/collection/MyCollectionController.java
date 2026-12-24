package com.javaboard.controller.collection;

import com.javaboard.controller.member.MyInfoLine;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.collection.CollectionAddresses;
import com.javaboard.service.collection.CollectionDirectory;
import com.javaboard.service.collection.CollectionEditor;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.collection.CollectionItems;
import com.javaboard.service.collection.CollectionSwitch;
import com.javaboard.service.collection.theme.ImportedTheme;
import com.javaboard.service.collection.theme.ThemeImport;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * 마이페이지 "내 글 모음": the member opens or closes their collection, dresses it and orders its posts. Every change goes
 * back to its box on the page with {@code saved} or {@code problem}. 404 while the site has collections off.
 */
@SitePage
@RequestMapping("/my/collection")
public class MyCollectionController {

    private static final String PAGE = "redirect:/my/collection";

    private final MyCollectionPage page;
    private final CollectionEditor editor;
    private final CollectionItems items;
    private final CollectionImages images;
    private final CollectionFooters footers;
    private final ThemeImport themes;
    private final CollectionAddresses addresses;

    public MyCollectionController(MyCollectionPage page, CollectionEditor editor, CollectionItems items,
                                  CollectionImages images, CollectionFooters footers, ThemeImport themes,
                                  CollectionAddresses addresses) {
        this.page = page;
        this.editor = editor;
        this.items = items;
        this.images = images;
        this.footers = footers;
        this.themes = themes;
        this.addresses = addresses;
    }

    @GetMapping
    public String show(@AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        return page.show(principal.getUserId(), new CollectionFooterForm(), false, model);
    }

    @PostMapping("/open")
    public String open(@RequestParam boolean open, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       RedirectAttributes flash) {
        editor.open(principal.getUserId(), open);
        return saved(flash, open ? "모음을 열었습니다." : "모음을 닫았습니다.", "");
    }

    /** Gives the collection an address; the last change allowed is asked about first. */
    @PostMapping("/address")
    public String address(@RequestParam(defaultValue = "") String address, @RequestParam(defaultValue = "false") boolean confirmed,
                          @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        try {
            if (addresses.change(principal.getUserId(), address, confirmed) == CollectionAddresses.Result.SAVED) {
                return saved(flash, "모음 주소를 저장했습니다.", "address");
            }
            flash.addFlashAttribute("addressLast", CollectionAddresses.written(address));
        } catch (BusinessException e) {
            flash.addFlashAttribute("addressProblem", e.getMessage());
        }
        flash.addFlashAttribute("addressTyped", address);
        return PAGE + "#address";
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
        return saved(flash, "색 테마를 바꿨습니다.", "theme");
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
            flash.addFlashAttribute("pictureProblem", e.getMessage());
            return PAGE + "#pictures";
        }
        return saved(flash, "그림을 바꿨습니다.", "pictures");
    }

    @PostMapping("/pictures/{kind}/delete")
    public String removePicture(@PathVariable String kind, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                RedirectAttributes flash) {
        images.remove(principal.getUserId(), kind(kind));
        return saved(flash, "그림을 뺐습니다.", "pictures");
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
                         Model model, RedirectAttributes flash) {
        try {
            footers.save(principal.getUserId(), form);
        } catch (BusinessException e) {
            if (!"content".equals(e.getField())) {
                throw e;
            }
            model.addAttribute("footerProblem", e.getMessage());
            return page.show(principal.getUserId(), form, true, model);
        }
        return saved(flash, "꼬리말을 저장했습니다.", "footer");
    }

    @PostMapping("/posts/{articleId}/move")
    public String move(@PathVariable Long articleId, @RequestParam MoveDirection direction,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        items.move(principal.getUserId(), articleId, direction);
        return PAGE + "#post-" + articleId;
    }

    @PostMapping("/posts/{articleId}/delete")
    public String remove(@PathVariable Long articleId, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         RedirectAttributes flash) {
        items.remove(principal.getUserId(), articleId);
        return saved(flash, "모음에서 뺐습니다. 원래 글은 그대로 있습니다.", "posts");
    }

    private static String saved(RedirectAttributes flash, String message, String box) {
        flash.addFlashAttribute("saved", message);
        return PAGE + (box.isEmpty() ? "" : "#" + box);
    }

    /** Whether it is open now, on 내 정보, while the site has collections. */
    @Component
    @Order(50)
    static class Line implements MyInfoLine {

        private final CollectionSwitch collectionSwitch;
        private final CollectionDirectory collections;

        Line(CollectionSwitch collectionSwitch, CollectionDirectory collections) {
            this.collectionSwitch = collectionSwitch;
            this.collections = collections;
        }

        @Override
        public Optional<MyInfoLine.Line> of(Long userId) {
            if (!collectionSwitch.enabled()) {
                return Optional.empty();
            }
            boolean open = collections.own(userId).filter(PostCollection::isOpen).isPresent();
            return Optional.of(new MyInfoLine.Line("my-collection-link", "내 글 모음", open ? "열림" : "닫힘", "/my/collection"));
        }
    }
}
