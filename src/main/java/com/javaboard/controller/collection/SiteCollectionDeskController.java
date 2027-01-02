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
 * The screen a site collection is changed on: its posts, its dress and what authors took down. Mapped twice, for the
 * member who manages it ({@link MySiteCollectionController}) and for administrators in the admin area; which one
 * someone may change is checked by {@link SiteCollectionDesk}. Every change goes back to its place on the screen with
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

    @GetMapping("/{id:\\d+}")
    public String posts(@PathVariable Long id, @ModelAttribute SiteCollectionSearch search,
                        @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        return this.page.posts(place, id, search, page, authentication, model);
    }

    @GetMapping("/{id:\\d+}/look")
    public String look(@PathVariable Long id, Authentication authentication, Model model) {
        return page.look(place, id, null, null, authentication, model);
    }

    @GetMapping("/{id:\\d+}/requests")
    public String requests(@PathVariable Long id, Model model) {
        return page.requests(place, id, model);
    }

    @PostMapping("/{id:\\d+}/open")
    public String open(@PathVariable Long id, @RequestParam boolean open, RedirectAttributes flash) {
        desk.open(id, open);
        return saved(flash, open ? "모음을 열었습니다." : "모음을 닫았습니다.", place.base(id));
    }

    /** Puts a post in ({@code code}: its board's) and goes back to the same search. */
    @PostMapping("/{id:\\d+}/posts")
    public String add(@PathVariable Long id, @RequestParam String code, @RequestParam Long articleId,
                      @RequestParam(defaultValue = "false") boolean fromRequests, @ModelAttribute SiteCollectionSearch search,
                      @RequestParam(defaultValue = "1") int page, Authentication authentication, RedirectAttributes flash) {
        var back = fromRequests ? place.base(id) + "/requests" : searched(id, search, page);
        try {
            picks.add(id, code, articleId, authentication);
        } catch (BusinessException e) {
            flash.addFlashAttribute("problem", e.getMessage());
            return "redirect:" + back;
        }
        return saved(flash, "모음에 넣었습니다.", back);
    }

    @PostMapping("/{id:\\d+}/posts/{articleId}/delete")
    public String remove(@PathVariable Long id, @PathVariable Long articleId, @ModelAttribute SiteCollectionSearch search,
                         @RequestParam(defaultValue = "1") int page, RedirectAttributes flash) {
        picks.remove(id, articleId);
        return saved(flash, "모음에서 뺐습니다. 게시판의 글은 그대로 있습니다.", picked(id, search, page));
    }

    @PostMapping("/{id:\\d+}/posts/{articleId}/move")
    public String move(@PathVariable Long id, @PathVariable Long articleId, @RequestParam CollectionMove.To to,
                       @RequestParam(required = false) Long before, @ModelAttribute SiteCollectionSearch search,
                       @RequestParam(defaultValue = "1") int page) {
        picks.move(id, articleId, new CollectionMove(to, before));
        return "redirect:" + picked(id, search, page) + "#post-" + articleId;
    }

    /** Back to the same search. */
    private String searched(Long id, SiteCollectionSearch search, int page) {
        return search.at(place.find(id)) + (page > 1 ? "&page=" + page : "");
    }

    /** Back to the posts in it: with the search when that is on the same screen. */
    private String picked(Long id, SiteCollectionSearch search, int page) {
        return place.findsApart() ? place.base(id) : searched(id, search, page);
    }

    @PostMapping("/{id:\\d+}/dress")
    public String dress(@PathVariable Long id, @Valid @ModelAttribute("nameForm") SiteCollectionNameForm name, BindingResult errors,
                        @RequestParam CollectionStyle style, @RequestParam(defaultValue = "") String theme,
                        Authentication authentication, Model model,
                        RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("nameProblem", errors.getFieldErrors().getFirst().getDefaultMessage());
            model.addAttribute("nameField", errors.getFieldErrors().getFirst().getField());
            return page.look(place, id, name, null, authentication, model);
        }
        return savedUnlessOlder(id, flash, () -> desk.dress(id, new SiteCollectionDressForm(name, style, theme)));
    }

    /** What was changed elsewhere since the page was opened is shown as it is now, with the reason. */
    private String savedUnlessOlder(Long id, RedirectAttributes flash, Runnable save) {
        try {
            save.run();
        } catch (BusinessException e) {
            if (e.getStatus() != HttpStatus.CONFLICT) {
                throw e;
            }
            flash.addFlashAttribute("problem", e.getMessage());
            return "redirect:" + place.base(id) + "/look";
        }
        return saved(flash, "저장했습니다.", place.base(id) + "/look");
    }

    /** The title and the introduction, where the style and the theme are picked apart from them. */
    @PostMapping("/{id:\\d+}/name")
    public String name(@PathVariable Long id, @Valid @ModelAttribute("nameForm") SiteCollectionNameForm name, BindingResult errors,
                       Authentication authentication, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("nameProblem", errors.getFieldErrors().getFirst().getDefaultMessage());
            model.addAttribute("nameField", errors.getFieldErrors().getFirst().getField());
            return page.look(place, id, name, null, authentication, model);
        }
        return savedUnlessOlder(id, flash, () -> desk.name(id, name));
    }

    @PostMapping("/{id:\\d+}/style")
    public String style(@PathVariable Long id, @RequestParam CollectionStyle style, RedirectAttributes flash) {
        desk.changeStyle(id, style);
        return saved(flash, "스타일을 바꿨습니다.", place.base(id) + "/look#style");
    }

    @PostMapping("/{id:\\d+}/theme")
    public String theme(@PathVariable Long id, @RequestParam(defaultValue = "") String theme, RedirectAttributes flash) {
        if (SiteCollectionDressForm.IMPORTED.equals(theme)) {
            // The colours in use already, sent back by the page's button.
            return "redirect:" + place.base(id) + "/look#theme";
        }
        desk.changeTheme(id, theme);
        return saved(flash, "색을 바꿨습니다.", place.base(id) + "/look#theme");
    }

    /** The colours of a theme's address, shown to choose from; nothing is saved yet. */
    @PostMapping("/{id:\\d+}/theme/address")
    public String themeAddress(@PathVariable Long id, @RequestParam(defaultValue = "") String url, RedirectAttributes flash) {
        flash.addFlashAttribute("themeUrl", url);
        return imported(id, flash, () -> themes.fromAddress(url));
    }

    @PostMapping("/{id:\\d+}/theme/code")
    public String themeCode(@PathVariable Long id, @RequestParam(defaultValue = "") String code, RedirectAttributes flash) {
        flash.addFlashAttribute("codeOpen", true);
        return imported(id, flash, () -> themes.fromCode(code));
    }

    private String imported(Long id, RedirectAttributes flash, Supplier<ImportedTheme> theme) {
        desk.require(id);
        try {
            flash.addFlashAttribute("imported", theme.get());
        } catch (BusinessException e) {
            flash.addFlashAttribute("themeProblem", e.getMessage());
            flash.addFlashAttribute("codeOpen", true);
        }
        return "redirect:" + place.base(id) + "/look#theme-import";
    }

    @PostMapping("/{id:\\d+}/theme/colors")
    public String themeColors(@PathVariable Long id, @RequestParam(defaultValue = "") String colors, RedirectAttributes flash) {
        desk.changeColors(id, colors);
        return saved(flash, "가져온 테마 색을 저장했습니다.", place.base(id) + "/look");
    }

    @PostMapping("/{id:\\d+}/pictures/banner")
    public String banner(@PathVariable Long id, @RequestParam(required = false) MultipartFile file,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        try {
            images.replace(desk.of(id), BoardPages.userId(principal), PostCollectionImage.Kind.BANNER, file);
        } catch (BusinessException e) {
            if (!"file".equals(e.getField())) {
                throw e;
            }
            flash.addFlashAttribute("bannerProblem", e.getMessage());
            return "redirect:" + place.base(id) + "/look#banner";
        }
        return saved(flash, "배너를 바꿨습니다.", place.base(id) + "/look#banner");
    }

    @PostMapping("/{id:\\d+}/pictures/banner/delete")
    public String removeBanner(@PathVariable Long id, RedirectAttributes flash) {
        images.remove(desk.of(id), PostCollectionImage.Kind.BANNER);
        return saved(flash, "배너를 뺐습니다.", place.base(id) + "/look#banner");
    }

    /** Saves the footer; a refused one stays in the editor with the reason. */
    @PostMapping("/{id:\\d+}/footer")
    public String footer(@PathVariable Long id, @ModelAttribute CollectionFooterForm form,
                         Authentication authentication, Model model, RedirectAttributes flash) {
        try {
            footers.save(desk.of(id), form);
        } catch (BusinessException e) {
            if (!"content".equals(e.getField())) {
                throw e;
            }
            model.addAttribute("footerProblem", e.getMessage());
            return page.look(place, id, null, form, authentication, model);
        }
        return saved(flash, "꼬리말을 저장했습니다.", place.base(id) + "/look#footer");
    }

    @PostMapping("/{id:\\d+}/footer/images")
    @ResponseBody
    public UploadedImage footerImage(@PathVariable Long id, @RequestParam(name = "file", required = false) MultipartFile file,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return images.uploadForFooter(desk.of(id), BoardPages.userId(principal), file);
    }

    private static String saved(RedirectAttributes flash, String message, String back) {
        flash.addFlashAttribute("saved", message);
        return "redirect:" + back;
    }
}
