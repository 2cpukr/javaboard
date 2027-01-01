package com.javaboard.service.linksummary;

import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The title a page gives itself to be shared by ({@code og:title}), for a page with too little text to ask an AI about: an
 * article behind a login or a payment. Only that one, not {@code <title>}: a check for bots has the latter alone ("Just a
 * moment..."), and so has a page whose scripts write it, with the name of the site. Nor is it taken when it is the site's
 * name or that of a login, a check or an error.
 */
final class PageHeadline {

    /** "로그인 | 가나신문", "네이버 : 로그인", "Sign in - Google Accounts" */
    private static final Pattern PARTS = Pattern.compile("\\s*[|:·>]\\s*|\\s+[-–—]\\s+");
    private static final Pattern NO_ARTICLE = Pattern.compile(String.join("|",
            "(?:\\S+에 )?(?:회원 ?)?로그인(?: ?(?:페이지|화면|하기|안내|해 ?주세요|하세요|하십시오|(?:이 )?필요.{0,10}))?",
            "(?:log|sign) ?in(?: page| required)?(?: (?:to|with) .{1,40})?",
            "just a moment", "one moment,? please", "attention required", "please wait", "access (?:to this page has been )?denied", "forbidden",
            "security check.{0,20}", "checking your browser.{0,40}", "verify(?:ing)? (?:that )?you are (?:a )?human.{0,20}", "are you (?:a )?(?:robot|human)", "(?:re)?captcha",
            "로봇이 ?아닙니다", "(?:보안|접속|본인|사람) ?확인(?: ?중)?", "자동 ?(?:입력|등록) ?방지.{0,10}", "접근(?:이)? ?(?:거부|차단|제한).{0,10}",
            "(?:(?:http|error|오류) ?)?[45]\\d\\d(?: (?:error|unauthorized|forbidden|not found|gone|too many requests|internal server error|bad gateway|service unavailable|에러|오류))?", "(?:page )?not found", "error", "(?:에러|오류)(?: ?(?:페이지|안내))?", "(?:페이지|글|게시물)(?:을|를) 찾을 수 없.{0,10}"),
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private PageHeadline() {
    }

    /** "" when there is none to show. */
    static String of(String html) {
        var metas = PageSource.metas(html);
        var title = metas.getOrDefault("og:title", "");
        return title.equalsIgnoreCase(metas.getOrDefault("og:site_name", "")) || Stream.concat(Stream.of(title), PARTS.splitAsStream(title))
                .map(part -> part.replaceFirst("[\\s.…!?]+$", "")).anyMatch(part -> NO_ARTICLE.matcher(part).matches()) ? "" : title;
    }
}
