package com.javaboard.dto.message;

import com.javaboard.dto.common.SearchField;
import com.javaboard.dto.common.TextSearch;

import java.util.List;

/**
 * A search in a message box: title, content or both, or the other member's nickname (the whole nickname, like a
 * board's author search), and the words (trimmed, at most 50 characters).
 */
public record MessageSearch(Field field, String query) implements TextSearch {

    public enum Field implements SearchField {
        TITLE_CONTENT("제목+내용"), TITLE("제목"), CONTENT("내용"), NICKNAME("닉네임");

        private final String label;

        Field(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public static final MessageSearch NONE = new MessageSearch(Field.TITLE_CONTENT, "");

    public MessageSearch {
        field = field == null ? Field.TITLE_CONTENT : field;
        query = TextSearch.normalize(query);
    }

    @Override
    public List<Field> fields() {
        return List.of(Field.values());
    }
}
