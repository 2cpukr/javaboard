package com.javaboard.support;

import java.util.regex.Pattern;

/** Helpers for asserting on rendered pages. */
public final class TestHtml {

    private TestHtml() {
    }

    /**
     * The page with content-hashed asset URLs turned back into their plain names
     * ({@code /admin/common-ui/admin-0123...cdef.css} becomes {@code /admin/common-ui/admin.css}).
     */
    public static String unversioned(String html) {
        return html.replaceAll("-[0-9a-f]{32}\\.(css|js)", ".$1");
    }

    /** What the first hidden box of the name holds, as the page sends it back; {@code null} when there is none. */
    public static String hidden(String html, String name) {
        var box = Pattern.compile("<input type=\"hidden\"[^>]*\\bname=\"" + name + "\"[^>]*\\bvalue=\"([^\"]*)\"").matcher(html);
        return box.find() ? box.group(1) : null;
    }
}
