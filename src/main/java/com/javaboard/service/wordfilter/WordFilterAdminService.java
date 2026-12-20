package com.javaboard.service.wordfilter;

import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.dto.wordfilter.WordFilterListView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and saves the word lists for the admin screen. Each changed list is saved through {@link SiteSettingService},
 * so it is audited as {@code SITE_SETTING_UPDATE} with its setting key (never the words) and the filter's cache empties.
 */
@Service
public class WordFilterAdminService {

    private final WordFilter wordFilter;
    private final SiteSettingService siteSettingService;

    public WordFilterAdminService(WordFilter wordFilter, SiteSettingService siteSettingService) {
        this.wordFilter = wordFilter;
        this.siteSettingService = siteSettingService;
    }

    @Transactional(readOnly = true)
    public List<WordFilterListView> all() {
        return Arrays.stream(WordFilterList.values()).map(list -> view(list, wordFilter.words(list))).toList();
    }

    /**
     * Replaces the given lists (by id); lists left out stay. Nothing is saved when one is invalid (400 on the list's id
     * as the field) or unknown. An unchanged list is not saved again.
     */
    @Transactional
    public List<WordFilterListView> update(Map<String, String> lists) {
        var parsed = new EnumMap<WordFilterList, List<String>>(WordFilterList.class);
        lists.forEach((id, value) -> {
            var list = WordFilterList.find(id).orElseThrow(() ->
                    new BusinessException(HttpStatus.BAD_REQUEST, "lists", "알 수 없는 목록입니다: " + id));
            try {
                parsed.put(list, WordFilterText.parse(value));
            } catch (WordFilterText.InvalidListException e) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, id, list.title() + ": " + e.getMessage());
            }
        });
        parsed.forEach((list, words) -> {
            if (!words.equals(wordFilter.words(list))) {
                siteSettingService.updateSetting(new SiteSettingUpdateRequest(list.settingKey(), String.join("\n", words)));
            }
        });
        return Arrays.stream(WordFilterList.values())
                .map(list -> view(list, parsed.containsKey(list) ? parsed.get(list) : wordFilter.words(list))).toList();
    }

    private static WordFilterListView view(WordFilterList list, List<String> words) {
        return new WordFilterListView(list.id(), list.title(), list.description(), String.join("\n", words), words.size());
    }
}
