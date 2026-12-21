package com.javaboard.controller.admin.wordfilter;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.wordfilter.WordFilterAdminService;
import com.javaboard.service.wordfilter.WordFilterText;
import com.javaboard.service.wordfilter.WordScanService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The admin screen for the banned and allowed words: one form with a list per box, saved through the API, and below it
 * a search of saved posts, comments and nicknames for the words the administrator types ({@link WordScanService}).
 */
@AdminMenu(value = "word-filter", label = "금지어", group = "사이트", order = 12,
        icon = "M18.364 18.364A9 9 0 0 0 5.636 5.636m12.728 12.728A9 9 0 0 1 5.636 5.636m12.728 12.728L5.636 5.636")
@AdminPage
public class WordFilterPageAdminController {

    private final WordFilterAdminService wordFilter;
    private final WordScanService wordScan;

    public WordFilterPageAdminController(WordFilterAdminService wordFilter, WordScanService wordScan) {
        this.wordFilter = wordFilter;
        this.wordScan = wordScan;
    }

    @GetMapping(value = "/admin/word-filter", produces = MediaType.TEXT_HTML_VALUE)
    public String wordFilterPage(Model model) {
        model.addAttribute("lists", wordFilter.all());
        model.addAttribute("maxWords", WordFilterText.MAX_WORDS);
        model.addAttribute("scanKinds", wordScan.kinds());
        model.addAttribute("maxScanHits", WordScanService.MAX_HITS);
        model.addAttribute("maxScanWords", WordScanService.MAX_WORDS);
        model.addAttribute("minScanWordLength", WordScanService.MIN_WORD_LENGTH);
        return "admin/word-filter";
    }
}
