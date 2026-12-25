package com.javaboard.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * The pages of a client refused before any page work: too many requests (429) and a blocked address (403), in the look
 * of {@code error.html}. Each is one small text made once, with its style and picture inside: a refused browser gets no
 * other file of the site, and a flood of refusals costs no template. Its policy allows that style and nothing else.
 */
enum RefusalPage {

    TOO_MANY(429, "잠시 후 다시 시도해 주세요", "짧은 시간에 요청이 너무 많았습니다.", """
            <g fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
            <path d="M117.500 90.500h17M117.500 113.500h17M119.500 90.500c0 6 3 8.500 6.500 11.500c3.500-3 6.500-5.500 6.500-11.500M119.500 113.500c0-6 3-8.500 6.500-11.500c3.500 3 6.500 5.500 6.500 11.500"/>
            </g>
            <path d="M122 112.500l4-4.500l4 4.500z" fill="#fff"/>"""),
    BLOCKED(HttpServletResponse.SC_FORBIDDEN, "접속이 차단되었습니다",
            "이 IP에서는 사이트를 이용할 수 없습니다.<br>관리자에게 문의해 주세요.", """
            <g fill="none" stroke="#fff" stroke-width="3.4" stroke-linecap="round">
            <circle cx="126" cy="102" r="11.500"/>
            <path d="M118 94l16 16"/>
            </g>""");

    private static final class Look {
        private static final String STYLE = """
            body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:16px;box-sizing:border-box;background:#f1f5f9;color:#64748b;font:14px/1.5 system-ui,-apple-system,"Apple SD Gothic Neo","Malgun Gothic",sans-serif;word-break:keep-all}
            main{box-sizing:border-box;width:100%;max-width:384px;padding:48px 24px;border-radius:16px;background:#fff;box-shadow:0 0 0 1px #e2e8f0,0 1px 2px rgb(0 0 0/.07);text-align:center}
            svg{color:#4f46e5}
            h1{margin:24px 0 8px;font-size:20px;line-height:1.4;color:#0f172a}
            p{margin:0}
            """;
        private static final String POLICY = "default-src 'none'; style-src 'sha256-" + sha256(STYLE)
                + "'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";
        /** The sheet of {@code fragments/error-picture.html}; the badge's sign is each page's own. */
        private static final String PAGE = """
            <!doctype html>
            <html lang="ko">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>{title}</title>
            <style>{style}</style>
            </head>
            <body>
            <main>
            <svg width="200" height="155" viewBox="0 0 176 136" role="img" aria-label="{status} 오류">
            <circle cx="88" cy="68" r="66" fill="currentColor" opacity=".1"/>
            <circle cx="22" cy="34" r="4" fill="currentColor" opacity=".25"/>
            <circle cx="156" cy="40" r="6" fill="currentColor" opacity=".18"/>
            <circle cx="30" cy="112" r="6" fill="currentColor" opacity=".18"/>
            <g transform="translate(48 16) rotate(-6 36 42)" stroke="currentColor">
            <path d="M8 4h44l16 16v60a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4z" fill="#fff" stroke-width="3" stroke-linejoin="round"/>
            <path d="M52 4v16h16" fill="none" stroke-width="3" stroke-linejoin="round"/>
            <text x="36" y="47" text-anchor="middle" font-size="24" font-weight="800" fill="currentColor" stroke="none">{status}</text>
            <path d="M16 60h34M16 71h18" fill="none" stroke-width="4" stroke-linecap="round" opacity=".35"/>
            </g>
            <circle cx="126" cy="102" r="23" fill="currentColor"/>{sign}</svg>
            <h1>{title}</h1>
            <p>{help}</p>
            </main>
            </body>
            </html>
            """;
    }

    private final int status;
    private final byte[] page;

    RefusalPage(int status, String title, String help, String sign) {
        this.status = status;
        this.page = Look.PAGE.replace("{style}", Look.STYLE).replace("{status}", String.valueOf(status))
                .replace("{title}", title).replace("{help}", help).replace("{sign}", sign)
                .getBytes(StandardCharsets.UTF_8);
    }

    /** Answers with the page, which no browser or proxy keeps. */
    void send(HttpServletResponse response) throws IOException {
        response.setStatus(status);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader("Content-Security-Policy", Look.POLICY);
        response.setContentType("text/html;charset=UTF-8");
        response.setContentLength(page.length);
        response.getOutputStream().write(page);
    }

    private static String sha256(String text) {
        try {
            return Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
