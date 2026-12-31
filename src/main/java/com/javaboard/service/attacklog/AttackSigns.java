package com.javaboard.service.attacklog;

import com.javaboard.domain.attacklog.AttackKind;
import com.javaboard.domain.attacklog.AttackLog;
import com.javaboard.service.visitor.VisitorAgent;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Whether a request looks like an attack, from its address (path and query string) and User-Agent alone; what members
 * write (posts, comments, messages) is never looked at. Nothing is refused on its word: pages refuse or escape what
 * they are sent by their own rules, and a member may well search a server forum for a command. So the signs are the
 * shapes attack tools send, not words like {@code select} or {@code /etc/passwd} by themselves.
 * <p>
 * It runs on every page request: only the first {@value #MAX_READ} characters are read, and every repetition in the
 * patterns is bounded, so no text can make it slow.
 */
public final class AttackSigns {

    /** One request that looks like an attack; {@code request}: the path and the one parameter or header with it, to store. */
    public record Attack(AttackKind kind, String request) {
    }

    static final int MAX_READ = 4_096;
    private static final int MAX_PATH_SHOWN = 120;
    /** The parameter people type in (searches): only what no one would look for counts there. */
    private static final String SEARCH = "q";

    /** Lookups a logging library or template engine would run, PHP and shell code. */
    private static final Pattern INJECTED = Pattern.compile(
            "\\$\\{ ?(?:jndi|lower|upper|env|sys|java|date|::-)[:-]|\\$\\{ ?(?:::-|t\\()|<\\?php\\b|<\\?=|\\(\\) ?\\{ ?:; ?}"
                    + "|\\\\think\\\\|call_user_func_array|java\\.lang\\.(?:runtime|processbuilder)|\\$\\((?:id|whoami|curl|wget|cat|nslookup)\\b");
    private static final Pattern SHELL = Pattern.compile(
            "(?:[;|`&\\n]|^) ?(?:/bin/|/usr/bin/)?(?:cat|id|whoami|uname|wget|curl|nslookup|ping|bash|sh|nc|powershell)(?: |\\$ifs|`|;|\\||$)");
    private static final Pattern NAMED = Pattern.compile(
            "^(?:class\\.module\\.classloader|allow_url_include|auto_prepend_file|-d allow_url)");
    private static final Pattern SQL = Pattern.compile(
            "\\bunion (?:all |distinct )?(?:\\( ?)?select\\b"
                    + "|['\"][) ]{0,5}(?:or|and|\\|\\||&&) [( ]{0,5}['\"]?\\w{1,40}['\"]? ?(?:=|<|>|like )"
                    + "|\\b(?:or|and) (\\d{1,10}) ?= ?\\1\\b"
                    + "|['\"][) ]{0,5}; ?(?:select|insert|drop|update|delete|exec|declare|waitfor)\\b"
                    + "|['\"][) ]{0,5};?--"
                    + "|\\bpg_sleep ?\\( ?\\d|\\bwaitfor delay ['\"]|\\bbenchmark ?\\( ?\\d|\\b(?:extractvalue|updatexml) ?\\( ?\\d"
                    + "|\\b(?:and|or|select|\\() ?sleep ?\\( ?\\d|\\bfrom information_schema\\.|\\bexec (?:master\\.\\.)?xp_cmdshell");
    private static final Pattern SCRIPT = Pattern.compile(
            "<script\\b|<iframe\\b[^>]{0,100}\\bsrc|<[a-z]{1,20}\\b[^>]{0,200}\\bon[a-z]{3,20} ?=|^ ?javascript:|['\"] ?on(?:error|load|click|focus|mouseover) ?=");
    private static final Pattern CLIMB = Pattern.compile(
            "(?:\\.\\.[/\\\\]){2}|\\.\\.[/\\\\](?:etc|windows|proc|\\.env)\\b|^(?:php|expect|zip|phar)://|^file:///?|^/proc/self/");
    private static final Pattern PASSWORD_FILE = Pattern.compile("^/etc/(?:passwd|shadow|hosts)\\b|\\bwin\\.ini$");
    private static final Pattern PATH_CLIMB = Pattern.compile("(?:^|/)\\.\\.(?:[/\\\\;]|$)|/;/");
    /** Files and programs this software does not have, that scanners ask every site for. */
    private static final Pattern PROBE = Pattern.compile(
            "/\\.(?!well-known(?:/|$))[a-z]"
                    + "|/(?:wp-(?:admin|login|content|includes|json|config)|xmlrpc\\.php|wlwmanifest\\.xml)"
                    + "|^/(?:phpmyadmin|pma|myadmin|adminer|mysqladmin|cgi-bin|actuator|solr|jenkins|hnap1|boaform|goform|owa|ecp|autodiscover"
                    + "|_ignition|telescope|server-status|manager/html|struts|jmx-console|web-console|geoserver|druid|nacos|sdk|\\+cscoe\\+|remote/login)(?:/|\\.php|$)"
                    + "|/vendor/phpunit/|/eval-stdin\\.php|/(?:phpinfo|info|shell|config|cmd|c99|r57|webshell)\\.php"
                    + "|\\.(?:sql|bak|old|swp|sqlite)(?:\\.gz|\\.zip)?$");
    private static final Pattern TOOL = Pattern.compile(
            "\\b(?:sqlmap|nikto|nuclei|masscan|zgrab|wpscan|dirbuster|gobuster|feroxbuster|ffuf|acunetix|nessus|openvas|netsparker"
                    + "|w3af|havij|jorgee|hydra|zmeu|whatweb|censysinspect|l9explore|l9tcpid)\\b");
    private static final Pattern SECRET_NAME = Pattern.compile(
            "(?i)(?:^|[_-])(?:pass(?:word|wd)?|pwd|token|secret|key|code|state|session(?:id)?)$");
    private static final Pattern STILL_ENCODED = Pattern.compile("%[0-9a-fA-F]{2}");

    private AttackSigns() {
    }

    /** {@code path} and {@code query} as sent (encoded); {@code query}, {@code userAgent} and {@code referer} may be null. */
    public static Optional<Attack> in(String path, String query, String userAgent, String referer) {
        var asked = decoded(cut(path));
        var found = inPath(asked);
        if (found == null && query != null) {
            for (var parameter : cut(query).split("&", 100)) {
                found = inParameter(asked, parameter);
                if (found != null) {
                    break;
                }
            }
        }
        if (found == null) {
            found = inHeader(asked, "User-Agent", userAgent);
        }
        if (found == null) {
            found = inHeader(asked, "Referer", referer);
        }
        return Optional.ofNullable(found);
    }

    private static Attack inPath(String path) {
        var text = plain(path);
        var kind = INJECTED.matcher(text).find() ? AttackKind.COMMAND
                : SQL.matcher(text).find() ? AttackKind.SQL
                : SCRIPT.matcher(text).find() ? AttackKind.SCRIPT
                : PATH_CLIMB.matcher(text).find() ? AttackKind.FILE
                : PROBE.matcher(text).find() ? AttackKind.PROBE : null;
        return kind == null ? null : attack(kind, path);
    }

    private static Attack inParameter(String path, String parameter) {
        int equals = parameter.indexOf('=');
        var name = decoded(equals < 0 ? parameter : parameter.substring(0, equals));
        var value = equals < 0 ? "" : decoded(parameter.substring(equals + 1));
        var kind = kindOf(plain(name), plain(value));
        return kind == null ? null : attack(kind, VisitorAgent.forStorage(path, MAX_PATH_SHOWN) + "?"
                + (equals < 0 ? name : name + "=" + (SECRET_NAME.matcher(name).find() ? "***" : value)));
    }

    private static AttackKind kindOf(String name, String value) {
        boolean typed = name.equals(SEARCH);
        if (INJECTED.matcher(value).find() || INJECTED.matcher(name).find() || NAMED.matcher(name).find()
                || !typed && SHELL.matcher(value).find()) {
            return AttackKind.COMMAND;
        }
        if (SQL.matcher(value).find()) {
            return AttackKind.SQL;
        }
        if (SCRIPT.matcher(value).find() || SCRIPT.matcher(name).find()) {
            return AttackKind.SCRIPT;
        }
        return CLIMB.matcher(value).find() || !typed && PASSWORD_FILE.matcher(value).find() ? AttackKind.FILE : null;
    }

    private static Attack inHeader(String path, String name, String value) {
        if (value == null) {
            return null;
        }
        var text = plain(cut(value));
        if (INJECTED.matcher(text).find()) {
            return attack(AttackKind.COMMAND, name + ": " + value);
        }
        return name.equals("User-Agent") && TOOL.matcher(text).find() ? attack(AttackKind.PROBE, path) : null;
    }

    private static Attack attack(AttackKind kind, String request) {
        return new Attack(kind, VisitorAgent.forStorage(request, AttackLog.MAX_REQUEST));
    }

    /** Lower case, SQL comments between words and runs of blanks as one space. */
    private static String plain(String text) {
        var plain = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '/' && text.startsWith("/**/", i)) {
                i += 3;
                c = ' ';
            }
            if (Character.isWhitespace(c)) {
                c = ' ';
            }
            if (c != ' ' || plain.isEmpty() || plain.charAt(plain.length() - 1) != ' ') {
                plain.append(c);
            }
        }
        return plain.toString().toLowerCase(Locale.ROOT);
    }

    /** Decoded, twice when it was encoded twice; as it is when it cannot be decoded. */
    private static String decoded(String text) {
        var once = decodedOnce(text);
        return STILL_ENCODED.matcher(once).find() ? decodedOnce(once) : once;
    }

    private static String decodedOnce(String text) {
        if (text.indexOf('%') < 0 && text.indexOf('+') < 0) {
            return text;
        }
        try {
            return URLDecoder.decode(text, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException malformed) {
            return text;
        }
    }

    private static String cut(String text) {
        return text.length() <= MAX_READ ? text : text.substring(0, MAX_READ);
    }
}
