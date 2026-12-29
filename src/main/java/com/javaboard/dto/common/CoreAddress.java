package com.javaboard.dto.common;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A web address without what only tells who sent the reader or who is paid for it (advertising and sharing marks,
 * affiliate codes), as members' posts and comments are stored (user decision 2026-12-29). Only names known to do nothing
 * else are taken out: an unknown one stays, for the page may not open without it. The rules are in the lists here; a site
 * whose addresses carry dozens of its own marks has the few names that choose the page instead ({@link #KEPT}).
 */
public final class CoreAddress {

    /** On a site (its host, as a pattern) and path: what to take out, or what alone to keep. */
    private record Rule(Pattern host, Pattern path, Pattern names) {

        static Rule of(String host, String path, String names) {
            return new Rule(Pattern.compile("(?:[a-z0-9-]+\\.){0,5}(?:" + host + ")"), Pattern.compile(path), Pattern.compile(names));
        }

        boolean covers(String host, String path) {
            return this.host.matcher(host).matches() && this.path.matcher(path).lookingAt();
        }
    }

    private static final Pattern ANYWHERE = Pattern.compile("utm_.*|fbclid|gclid|gclsrc|gbraid|wbraid|dclid|gad_.*|msclkid|yclid|ttclid"
            + "|twclid|igshid|igsh|srsltid|mc_cid|mc_eid|_ga|_gl|_hsenc|_hsmi|napm|nt_(?:source|medium|detail|keyword)"
            + "|n_(?:media|query|rank|ad|ad_.*|keyword|keyword_.*|campaign_type|match|network)|aff_.*|affid|affiliate|affiliate_?id");
    private static final List<Rule> TAKEN = List.of(
            Rule.of("youtube\\.com|youtu\\.be", "", "si|feature|pp|ab_channel"),
            Rule.of("spotify\\.com", "", "si"),
            Rule.of("x\\.com|twitter\\.com", "", "s|t|ref_src|ref_url"),
            Rule.of("amazon\\.(?:com|co\\.jp|co\\.uk|de|ca)", "", "tag|linkcode|linkid|ref|ref_|creative|creativeasin|camp|ascsubtag"
                    + "|pd_rd_.*|pf_rd_.*|content-id|crid|sprefix|qid|sr|dib|dib_tag"),
            Rule.of("aliexpress\\.(?:com|us)", "", "spm|scm|scm_id|scm-url|algo_.*|pdp_.*|curpageloguid|utparam-url|gps-id|pvid|_t|sk"
                    + "|terminal_id|afsmartredirect|aem_p4p_detail|search_p4p_id|btsid|ws_ab_test|srcsns|spreadtype|spreadcode|mall_affr|dp|cv|af|cn"));
    private static final List<Rule> KEPT = List.of(
            Rule.of("coupang\\.com", "/v[pm]/products/", "itemid|vendoritemid"),
            Rule.of("google\\.(?:com|co\\.[a-z]{2})", "/search", "q|tbm|udm|tbs|start"),
            Rule.of("search\\.naver\\.com", "/", "query|where|ssc|start"));
    /** Amazon writes where the reader pressed into the path. */
    private static final Rule PATH_MARK = Rule.of("amazon\\.(?:com|co\\.jp|co\\.uk|de|ca)", "", "");

    private CoreAddress() {
    }

    /** The text with its web addresses stripped; the rest of it as it is. */
    public static String in(String text) {
        return in(text, (before, after) -> {
        });
    }

    /** {@link #in(String)}, telling {@code changed} each address that was not as it is now. */
    public static String in(String text, BiConsumer<String, String> changed) {
        if (text == null || !text.contains("://")) {
            return text;
        }
        return LinkedText.of(text).stream().map(part -> {
            var address = part.href() == null ? part.text() : of(part.href());
            if (!address.equals(part.text())) {
                changed.accept(part.text(), address);
            }
            return address;
        }).collect(Collectors.joining());
    }

    /** The address stripped, or as it is when it has nothing to take out. */
    public static String of(String address) {
        if (!address.contains("://")) {
            return address;
        }
        int from = address.indexOf("://") + 3;
        int fragment = address.indexOf('#');
        var rest = fragment < 0 ? "" : address.substring(fragment);
        var page = fragment < 0 ? address : address.substring(0, fragment);
        int query = page.indexOf('?');
        var before = query < 0 ? page : page.substring(0, query);
        int slash = before.indexOf('/', from);
        var host = before.substring(from, slash < 0 ? before.length() : slash).toLowerCase(Locale.ROOT);
        var path = slash < 0 ? "" : before.substring(slash);
        if (PATH_MARK.covers(host, path)) {
            before = before.replaceFirst("/ref=[^/]*$", "");
        }
        if (query < 0) {
            return before + rest;
        }
        var values = page.substring(query + 1).split("&", -1);
        var kept = Arrays.stream(values).filter(value -> stays(host, path, value)).collect(Collectors.joining("&"));
        if (kept.length() == page.length() - query - 1) {
            return before + page.substring(query) + rest;
        }
        return before + (kept.isEmpty() ? "" : "?" + kept) + rest;
    }

    private static boolean stays(String host, String path, String value) {
        var name = value.replaceFirst("=.*$", "").toLowerCase(Locale.ROOT);
        for (var rule : KEPT) {
            if (rule.covers(host, path)) {
                return rule.names().matcher(name).matches();
            }
        }
        return !ANYWHERE.matcher(name).matches()
                && TAKEN.stream().noneMatch(rule -> rule.covers(host, path) && rule.names().matcher(name).matches());
    }
}
