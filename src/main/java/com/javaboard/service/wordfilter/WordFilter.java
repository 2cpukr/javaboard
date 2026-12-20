package com.javaboard.service.wordfilter;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The banned-word check for what members type ({@link WordFilterList}): posts, comments and messages use the content
 * list ({@link NoBannedWords} on their form fields); nicknames the nickname list; board and site searches the search
 * list only. Two lists hide rather than refuse: posts with a search-hidden word are left out of search results
 * ({@code ArticleTextMatch.noneOf}), keywords with a popular-hidden word out of the popular keywords. Allowed words are exceptions in every list. The lists
 * are read from the site settings through a short cache, emptied when one is saved.
 */
@Component
public class WordFilter implements SiteSettingDefinitions {

    private final Map<WordFilterList, CachedSetting<List<String>>> lists = new EnumMap<>(WordFilterList.class);

    public WordFilter(SiteSettingRepository repository,
                      @Value("${javaboard.word-filter.cache-ttl:30s}") Duration cacheTtl) {
        for (var list : WordFilterList.values()) {
            lists.put(list, new CachedSetting<>(repository, list.settingKey(), WordFilter::words,
                    words(list.defaultWords()).orElseThrow(), cacheTtl));
        }
    }

    private static Optional<List<String>> words(String value) {
        try {
            return Optional.of(WordFilterText.parse(value));
        } catch (WordFilterText.InvalidListException e) {
            return Optional.empty();
        }
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POSTING;
    }

    @Override
    public String settingsPage() {
        return "/admin/word-filter";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return Arrays.stream(WordFilterList.values()).map(list -> new SiteSettingDefinition(list.settingKey(), "STRING",
                list.defaultWords(), list.title() + " (한 줄에 하나, 관리자 > 금지어 화면에서 수정)", WordFilterText::storedForm,
                "단어는 한 줄에 하나씩, 글자나 숫자가 들어간 " + WordFilterText.MAX_WORD_LENGTH + "자 이하로 "
                        + WordFilterText.MAX_WORDS + "개까지 입력하세요.")).toList();
    }

    /** The words of a list now in force. */
    @Transactional(readOnly = true)
    public List<String> words(WordFilterList list) {
        return lists.get(list).get();
    }

    /** The banned word (content list) in a post, comment or message text. */
    @Transactional(readOnly = true)
    public Optional<String> findInContent(String text) {
        return WordMatcher.of(words(WordFilterList.CONTENT), words(WordFilterList.ALLOWED)).find(text);
    }

    /** The banned word (nickname list only; the content list is not for nicknames) in a nickname. */
    @Transactional(readOnly = true)
    public Optional<String> findInNickname(String nickname) {
        return WordMatcher.of(words(WordFilterList.NICKNAME), words(WordFilterList.ALLOWED)).find(nickname);
    }

    /** The banned word (search list only; the content and nickname lists are not for searches) in a search query. */
    @Transactional(readOnly = true)
    public Optional<String> findInSearch(String query) {
        if (query == null || query.isBlank()) {
            return Optional.empty();
        }
        return WordMatcher.of(words(WordFilterList.SEARCH), words(WordFilterList.ALLOWED)).find(query);
    }

    /**
     * Whether a popular search keyword may be shown: not when it holds a word of the popular-hidden list or of the
     * search banned-word list (allowed words are exceptions, as everywhere).
     */
    @Transactional(readOnly = true)
    public boolean shownAsPopular(String keyword) {
        return findInSearch(keyword).isEmpty()
                && WordMatcher.of(words(WordFilterList.POPULAR_HIDDEN), words(WordFilterList.ALLOWED)).find(keyword).isEmpty();
    }

    /** Refuses (400 on field {@code nickname}) a nickname with a banned word. */
    public void requireAllowedNickname(String nickname) {
        findInNickname(nickname).ifPresent(word -> {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", "닉네임에 쓸 수 없는 단어가 들어 있습니다: " + word);
        });
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        lists.forEach((list, cached) -> {
            if (list.settingKey().equals(event.key())) {
                cached.evict();
            }
        });
    }
}
