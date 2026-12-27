package com.javaboard.service.wordfilter;

import java.util.Arrays;
import java.util.Optional;

/**
 * The word lists administrators keep on {@code /admin/word-filter}, each in its own site setting (one word per line).
 * Banned words refuse text that contains them anywhere, ignoring spaces, punctuation and letter case; allowed words
 * are exceptions that contain a banned word but are fine (e.g. "시발점" when "시발" is banned).
 */
public enum WordFilterList {

    CONTENT("content", "글·댓글·쪽지·덕담 금지어", "word_filter.content",
            "게시판 글 제목·본문, 댓글, 쪽지 제목·내용, 출석 덕담에 들어가면 저장하지 않습니다.", ""),
    NICKNAME("nickname", "닉네임 금지어", "word_filter.nickname",
            "회원가입·SNS 가입·정보 수정 때 닉네임에 적용됩니다.",
            String.join("\n", "admin", "administrator", "webmaster", "sysop", "관리자", "운영자", "운영진", "운영팀",
                    // What the site shows in place of a name.
                    "탈퇴한 회원", "차단한 회원", "삭제된 회원")),
    SEARCH("search", "검색 금지어", "word_filter.search",
            "게시판 검색과 전체 검색에 들어가면 검색하지 않으며, 글쓰기 금지어와 따로 적용됩니다.", ""),
    SEARCH_HIDDEN("search-hidden", "검색 결과 숨김어", "word_filter.search_hidden",
            "제목이나 본문에 이 단어가 들어간 글은 게시판 검색·전체 검색 결과에 나오지 않습니다(글은 그대로 있고 목록에는 보입니다).", ""),
    POPULAR_HIDDEN("popular-hidden", "인기 검색어 숨김어", "word_filter.popular_hidden",
            "이 단어가 들어간 검색어는 검색 화면의 인기 검색어에 나오지 않습니다(검색은 됩니다). 검색 금지어도 나오지 않습니다.", ""),
    ALLOWED("allowed", "허용어(예외)", "word_filter.allowed",
            "금지어를 포함하지만 써도 되는 단어입니다. 이 단어 안에 들어간 금지어는 걸리지 않습니다.", "");

    private final String id;
    private final String title;
    private final String settingKey;
    private final String description;
    private final String defaultWords;

    WordFilterList(String id, String title, String settingKey, String description, String defaultWords) {
        this.id = id;
        this.title = title;
        this.settingKey = settingKey;
        this.description = description;
        this.defaultWords = defaultWords;
    }

    public static Optional<WordFilterList> find(String id) {
        return Arrays.stream(values()).filter(list -> list.id.equals(id)).findFirst();
    }

    public String id() { return id; }
    public String title() { return title; }
    public String settingKey() { return settingKey; }
    public String description() { return description; }
    public String defaultWords() { return defaultWords; }
}
