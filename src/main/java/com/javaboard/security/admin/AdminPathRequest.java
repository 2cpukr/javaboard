package com.javaboard.security.admin;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * A request that came in at {@code /<secret>/admin/...} (or a module door {@code /<door>/...}), shown to the application
 * as {@code /admin/...}: the security chains, controllers and saved sign-in redirects all keep working with the plain
 * admin addresses.
 */
class AdminPathRequest extends HttpServletRequestWrapper {

    private final String prefix;
    private final String replacement;

    AdminPathRequest(HttpServletRequest request, String prefix) {
        this(request, prefix, "");
    }

    /** {@code prefix} at the start of the path read as {@code replacement}. */
    AdminPathRequest(HttpServletRequest request, String prefix, String replacement) {
        super(request);
        this.prefix = prefix;
        this.replacement = replacement;
    }

    @Override
    public String getRequestURI() {
        var uri = super.getRequestURI();
        var context = getContextPath().length();
        return uri.substring(0, context) + replacement + uri.substring(context + prefix.length());
    }

    @Override
    public StringBuffer getRequestURL() {
        var url = super.getRequestURL().toString();
        var host = url.substring(0, url.length() - super.getRequestURI().length());
        return new StringBuffer(host).append(getRequestURI());
    }

    @Override
    public String getServletPath() {
        var path = super.getServletPath();
        return path.equals(prefix) || path.startsWith(prefix + "/") ? replacement + path.substring(prefix.length()) : path;
    }
}
