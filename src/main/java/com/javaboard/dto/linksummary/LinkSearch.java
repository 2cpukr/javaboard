package com.javaboard.dto.linksummary;

import com.javaboard.dto.common.SearchField;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.common.TextSearch;

import java.util.List;

/** A search of "오늘의 링크": the words are looked for in a link's source, title and summary together. */
public record LinkSearch(String query) implements TextSearch {

    public static final LinkSearch NONE = new LinkSearch(null);

    private enum Field implements SearchField {
        ALL;

        @Override
        public String label() {
            return "링크";
        }
    }

    public LinkSearch {
        query = TextSearch.normalize(query);
    }

    @Override
    public SearchField field() {
        return Field.ALL;
    }

    @Override
    public List<? extends SearchField> fields() {
        return List.of(Field.values());
    }

    @Override
    public SearchWords words() {
        return SearchWords.ofPosts(query);
    }

    /** One place to look, so the address does not name it. */
    @Override
    public String link(int page) {
        var link = TextSearch.super.link(page);
        return link.replace("field=ALL&", "");
    }
}
