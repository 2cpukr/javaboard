package com.javaboard.controller.collection;

import com.javaboard.controller.board.BoardPages;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.dto.collection.CollectionMove;
import com.javaboard.service.collection.theme.ImportedTheme;
import com.javaboard.dto.collection.SiteCollectionDressForm;
import com.javaboard.dto.collection.SiteCollectionNameForm;
import com.javaboard.dto.collection.SiteCollectionSearch;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionPicks;
import com.javaboard.service.collection.theme.ThemeImport;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * The screen the site's 모음 is changed on: its posts, its dress and what authors took down. Mapped twice, for the
 * members who manage it ({@link MySiteCollectionController}) and for administrators in the admin area; who
 * may is checked by {@link SiteCollectionDesk}. Every change goes back to its place on the screen with
 * {@code saved} or {@code problem}.
 */
public abstract class SiteCollectionDeskController {

    private final SiteCollectionDeskPage page;
    private final SiteCollectionDesk desk;
    private final SiteCollectionPicks picks;
    private final CollectionImages images;
    private final CollectionFooters footers;
    private final ThemeImport themes;
    private final SiteCollectionDeskPlace place;

    protected SiteCollectionDeskController(SiteCollectionDeskParts parts, SiteCollectionDeskPlace place) {
        this.page = parts.page();
        this.desk = parts.desk();
        this.picks = parts.picks();
        this.images = parts.images();
        this.footers = parts.footers();
        this.themes = parts.themes();
        this.place = place;
    }

    @GetMapping
    public String posts(@ModelAttribute SiteCollectionSearch search,
                        @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        return this.page.posts(place, search, page, authentication, model);
    }

    @GetMapping("/look")
    public String look(Authentication authentication, Model model) {
        return page.look(place, null, null, authentication, model);
    }

    @GetMapping("/requests")
    public String requests(Model model) {
        return page.requests(place, model);
    }

    @PostMapping("/open")
    public String open(@RequestParam boolean open, RedirectAttributes flash) {
        desk.open(open);
        return saved(flash, open ? "모음을 열었습니다." : "모음을 닫았습니다.", place.path());
    }

    /** Puts a post in ({@code code}: its board's) and goes back to the same search. */
    @PostMapping("/posts")
    public String add(@RequestParam String code, @RequestParam Long articleId,
                      @RequestParam(defaultValue = "false") boolean fromRequests, @ModelAttribute SiteCollectionSearch search,
                      @RequestParam(defaultValue = "1") int page, Authentication authentication, RedirectAttributes flash) {
        var back = fromRequests ? place.path() + "/requests" : searched(search, page);
        try {
            picks.add(code, articleId, authentication);
        } catch (BusinessException e) {
            flash.addFlashAttribute("problem", e.getMessage());
            return "redirect:" + back;
        }
        return saved(flash, "모음에 넣었습니다.", back);
    }

    @PostMapping("/posts/{articleId}/delete")
    public String remove(@PathVariable Long articleId, @ModelAttribute SiteCollectionSearch search,
                         @RequestParam(defaultValue = "1") int page, RedirectAttributes flash) {
        picks.remove(articleId);
        return saved(flash, "모음에서 뺐습니다. 게시판의 글은 그대로 있습니다.", picked(search, page));
    }

    @PostMapping("/posts/{articleId}/move")
    public String move(@PathVariable Long articleId, @RequestParam CollectionMove.To to,
                       @RequestParam(required = false) Long before, @ModelAttribute SiteCollectionSearch search,
                       @RequestParam(defaultValue = "1") int page) {
        picks.move(articleId, new CollectionMove(to, before));
        return "redirect:" + picked(search, page) + "#post-" + articleId;
    }

    /** The same for a row dragged to its place, which is there already (site-ui/sort-rows.js). */
    @PostMapping(value = "/posts/{articleId}/move", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> moveInPlace(@PathVariable Long articleId, @RequestParam CollectionMove.To to,
                                            @RequestParam(required = false) Long before) {
        picks.move(articleId, new CollectionMove(to, before));
        return ResponseEntity.noContent().build();
    }

    /** Back to the same search. */
    private String searched(SiteCollectionSearch search, int page) {
        return search.at(place.find()) + (page > 1 ? "&page=" + page : "");
    }

    /** Back to the posts in it: with the search when that is on the same screen. */
    private String picked(SiteCollectionSearch search, int page) {
        return place.findsApart() ? place.path() : searched(search, page);
    }

    @PostMapping("/dress")
    public String dress(@Valid @ModelAttribute("nameForm") SiteCollectionNameForm name, BindingResult errors,
                        @RequestParam CollectionStyle style, @RequestParam(defaultValue = "") String theme,
                        Authentication authentication, Model model,
                        RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("nameProblem", errors.getFieldErrors().getFirst().getDefaultMessage());
            model.addAttribute("nameField", errors.getFieldErrors().getFirst().getField());
            return page.look(place, name, null, authentication, model);
        }
        return savedUnlessOlder(flash, () -> desk.dress(new SiteCollectionDressForm(name, style, theme)));
    }

    /** What was changed elsewhere since the page was opened is shown as it is now, with the reason. */
    private String savedUnlessOlder(RedirectAttributes flash, Runnable save) {
        try {
            save.run();
        } catch (BusinessException e) {
            if (e.getStatus() != HttpStatus.CONFLICT) {
                throw e;
            }
            flash.addFlashAttribute("problem", e.getMessage());
            return "redirect:" + place.path() + "/look";
        }
        return saved(flash, "저장했습니다.", place.path() + "/look");
    }

    /** The title and the introduction, where the style and the theme are picked apart from them. */
    @PostMapping("/name")
    public String name(@Valid @ModelAttribute("nameForm") SiteCollectionNameForm name, BindingResult errors,
                       Authentication authentication, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("nameProblem", errors.getFieldErrors().getFirst().getDefaultMessage());
            model.addAttribute("nameField", errors.getFieldErrors().getFirst().getField());
            return page.look(place, name, null, authentication, model);
        }
        return savedUnlessOlder(flash, () -> desk.name(name));
    }

    @PostMapping("/style")
    public String style(@RequestParam CollectionStyle style, RedirectAttributes flash) {
        desk.changeStyle(style);
        return saved(flash, "스타일을 바꿨습니다.", place.path() + "/look#style");
    }

    @PostMapping("/theme")
    public String theme(@RequestParam(defaultValue = "") String theme, RedirectAttributes flash) {
        if (SiteCollectionDressForm.IMPORTED.equals(theme)) {
            // The colours in use already, sent back by the page's button.
            return "redirect:" + place.path() + "/look#theme";
        }
        desk.changeTheme(theme);
        return saved(flash, "색을 바꿨습니다.", place.path() + "/look#theme");
    }

    /** The colours of a theme's address, shown to choose from; nothing is saved yet. */
    @PostMapping("/theme/address")
    public String themeAddress(@RequestParam(defaultValue = "") String url, RedirectAttributes flash) {
        flash.addFlashAttribute("themeUrl", url);
        return imported(flash, () -> themes.fromAddress(url));
    }

    @PostMapping("/theme/code")
    public String themeCode(@RequestParam(defaultValue = "") String code, RedirectAttributes flash) {
        flash.addFlashAttribute("codeOpen", true);
        return imported(flash, () -> themes.fromCode(code));
    }

    private String imported(RedirectAttributes flash, Supplier<ImportedTheme> theme) {
        desk.require();
        try {
            flash.addFlashAttribute("imported", theme.get());
        } catch (BusinessException e) {
            flash.addFlashAttribute("themeProblem", e.getMessage());
            flash.addFlashAttribute("codeOpen", true);
        }
        return "redirect:" + place.path() + "/look#theme-import";
    }

    @PostMapping("/theme/colors")
    public String themeColors(@RequestParam(defaultValue = "") String colors, RedirectAttributes flash) {
        desk.changeColors(colors);
        return saved(flash, "가져온 테마 색을 저장했습니다.", place.path() + "/look");
    }

    @PostMapping("/pictures/banner")
    public String banner(@RequestParam(required = false) MultipartFile file,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        try {
            images.replace(desk.of(), BoardPages.userId(principal), PostCollectionImage.Kind.BANNER, file);
        } catch (BusinessException e) {
            if (!"file".equals(e.getField())) {
                throw e;
            }
            flash.addFlashAttribute("bannerProblem", e.getMessage());
            return "redirect:" + place.path() + "/look#banner";
        }
        return saved(flash, "배너를 바꿨습니다.", place.path() + "/look#banner");
    }

    @PostMapping("/pictures/banner/delete")
    public String removeBanner(RedirectAttributes flash) {
        images.remove(desk.of(), PostCollectionImage.Kind.BANNER);
        return saved(flash, "배너를 뺐습니다.", place.path() + "/look#banner");
    }

    /** Saves the footer; a refused one stays in the editor with the reason. */
    @PostMapping("/footer")
    public String footer(@ModelAttribute CollectionFooterForm form,
                         Authentication authentication, Model model, RedirectAttributes flash) {
        try {
            footers.save(desk.of(), form);
        } catch (BusinessException e) {
            if (!"content".equals(e.getField())) {
                throw e;
            }
            model.addAttribute("footerProblem", e.getMessage());
            return page.look(place, null, form, authentication, model);
        }
        return saved(flash, "꼬리말을 저장했습니다.", place.path() + "/look#footer");
    }

    @PostMapping("/footer/images")
    @ResponseBody
    public UploadedImage footerImage(@RequestParam(name = "file", required = false) MultipartFile file,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return images.uploadForFooter(desk.of(), BoardPages.userId(principal), file);
    }

    private static String saved(RedirectAttributes flash, String message, String back) {
        flash.addFlashAttribute("saved", message);
        return "redirect:" + back;
    }
}
