package com.javaboard.config.custom;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * What the custom folder may not replace, so a custom copy can never change an admin screen: every {@code admin/}
 * template, every shipped fragment an admin template includes, directly or through another fragment (today
 * {@code fragments/form}, {@code fragments/editor}, {@code fragments/policy}), and every {@code /site-ui/} file those
 * templates load (today {@code editor.js}, {@code rich.css}), found by reading the shipped templates. Only the tab
 * icons ({@link #TAB_ICONS}) stay the site's to replace: admin pages show them too, but a picture runs nothing.
 */
final class ProtectedTemplates {

    private static final Pattern REFERENCE = Pattern.compile("~\\{\\s*([\\w/-]+)");
    private static final Pattern SITE_ASSET = Pattern.compile("/" + CustomFiles.SITE_ASSETS + "/([\\w./-]+)");
    private static final String ROOT = "templates/";
    /** The pictures {@code fragments/site-icon} links, by exact name; the fragment itself is protected. */
    private static final Set<String> TAB_ICONS = Set.of("icons/favicon.ico", "icons/favicon-32.png",
            "icons/favicon-192.png", "icons/apple-touch-icon.png");

    private final Set<String> shared = new TreeSet<>();
    private final Set<String> assets = new TreeSet<>();

    ProtectedTemplates() {
        scan();
    }

    boolean covers(String template) {
        return template.startsWith(CustomFiles.PROTECTED) || shared.contains(template);
    }

    /** The non-admin fragments the admin templates use, sorted (for the startup log). */
    Set<String> shared() {
        return shared;
    }

    /** Whether this {@code /site-ui/} file (path below it) is loaded by an admin screen and is not a tab icon. */
    boolean coversAsset(String path) {
        return assets.contains(path);
    }

    /** The {@code /site-ui/} files admin screens load except the tab icons, sorted (for the startup log). */
    Set<String> assets() {
        return assets;
    }

    private void scan() {
        var pending = new ArrayDeque<Resource>();
        try {
            for (var resource : new PathMatchingResourcePatternResolver().getResources("classpath*:" + ROOT + CustomFiles.PROTECTED + "**/*.html")) {
                pending.add(resource);
            }
            while (!pending.isEmpty()) {
                var content = pending.poll().getContentAsString(StandardCharsets.UTF_8);
                var matcher = REFERENCE.matcher(content);
                while (matcher.find()) {
                    var name = matcher.group(1);
                    var shipped = new ClassPathResource(ROOT + name + ".html");
                    if (!name.startsWith(CustomFiles.PROTECTED) && shipped.exists() && shared.add(name)) {
                        pending.add(shipped);
                    }
                }
                var asset = SITE_ASSET.matcher(content);
                while (asset.find()) {
                    assets.add(asset.group(1));
                }
                assets.removeAll(TAB_ICONS);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
