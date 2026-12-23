package com.javaboard.repository.common;

import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.common.TextSearch;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Query conditions for searches: every word of the search ({@link SearchWords}) found, ignoring case, in one of the
 * places to look (plain {@code LIKE} on lower case, so any database runs it; PostgreSQL speeds it up with trigram
 * indexes, V35).
 */
public final class TextMatch {

    /** One place a word may be found, e.g. a text attribute or a related row. */
    @FunctionalInterface
    public interface Place<T> {
        Predicate contains(Root<T> root, CriteriaQuery<?> query, CriteriaBuilder cb, String likePattern);
    }

    private static final Pattern NOT_A_LETTER = Pattern.compile("[\\p{ASCII}&&[^a-z0-9]]");

    private TextMatch() {
    }

    /** A text attribute of the entity, compared in lower case. */
    public static <T> Place<T> attribute(String name) {
        return (root, query, cb, pattern) -> cb.like(cb.lower(root.get(name)), pattern, '\\');
    }

    /** Every word is in at least one of the places; no words, nothing matches. */
    public static <T> Specification<T> everyWord(SearchWords words, List<Place<T>> places) {
        return (root, query, cb) -> {
            if (words.isEmpty()) {
                return cb.disjunction();
            }
            return cb.and(words.words().stream().map(SearchWords::likePattern)
                    .map(pattern -> cb.or(places.stream().map(place -> place.contains(root, query, cb, pattern))
                            .toArray(Predicate[]::new)))
                    .toArray(Predicate[]::new));
        };
    }

    public static <T> Specification<T> contains(String attribute, TextSearch search) {
        return everyWord(search.words(), List.of(attribute(attribute)));
    }

    /**
     * The attributes as one lower-case text, a line each, to be read post by post: a word has no line break, so it is in
     * this text when it is in one of them. No index is on it, so PostgreSQL keeps to the order asked for (and looks no
     * word up in its column statistics while planning, which took 25 ms a query for a long list of words).
     */
    public static Expression<String> readText(Path<?> item, CriteriaBuilder cb, String... attributes) {
        Expression<String> text = cb.concat(item.<String>get(attributes[0]), "\n");
        for (int i = 1; i < attributes.length; i++) {
            text = cb.concat(cb.concat(text, item.<String>get(attributes[i])), "\n");
        }
        return cb.lower(text);
    }

    /**
     * None of the words is in any of the attributes (ignoring case, anywhere in the text); no words, always true.
     * One regular expression of all the words ({@code a|b|c}) over the attributes together, so each text is read once
     * however many words there are: a {@code LIKE} per word read it once for each (load test: 200 words, 75 s → 3.5 s
     * for 50,000 posts).
     */
    public static Predicate noneOf(Collection<String> words, Path<?> item, CriteriaBuilder cb, String... attributes) {
        if (words.isEmpty()) {
            return cb.conjunction();
        }
        var anyWord = ((HibernateCriteriaBuilder) cb).value(anyOf(words));
        return cb.isFalse(cb.function("regexp_like", Boolean.class, readText(item, cb, attributes), anyWord));
    }

    /**
     * A regular expression that finds any of the words as they are (lower case). Everything in ASCII but letters and
     * digits is escaped, which PostgreSQL, MySQL, MariaDB and H2 all read as the character itself.
     */
    static String anyOf(Collection<String> words) {
        return words.stream().map(word -> NOT_A_LETTER.matcher(word.toLowerCase(Locale.ROOT)).replaceAll("\\\\$0"))
                .collect(Collectors.joining("|"));
    }

    /** Every word in either attribute (e.g. title or content). */
    public static <T> Specification<T> eitherContains(String first, String second, TextSearch search) {
        return everyWord(search.words(), List.of(attribute(first), attribute(second)));
    }
}
