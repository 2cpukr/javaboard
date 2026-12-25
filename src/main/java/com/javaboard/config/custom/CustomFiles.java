package com.javaboard.config.custom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The site's own screens, kept apart from the shipped ones, from two places: the custom folder
 * ({@code JAVABOARD_CUSTOM_DIR}, default {@code ./custom}) and the {@code custom/} folder packaged in the jar by a site
 * build (a site repository built together with javaboard, DEVELOPMENT.md "4"; classpath prefix
 * {@code javaboard.custom.packaged}, only changed by tests). A file at {@code custom/templates/<path>} or
 * {@code custom/static/site-ui/<path>} is used instead of the shipped file of the same path (or added, when there is
 * none), the folder first, then the packaged one, so updating javaboard never touches it and every file not copied
 * keeps getting the shipped improvements. Admin screens ({@value #PROTECTED} and the shared fragments they include,
 * {@link ProtectedTemplates}) are never replaced from either; only the jar may add admin templates javaboard does not
 * ship ({@link #isNewAdmin}), the screens of a site's own admin menus.
 * {@code custom/static/site-ui/custom.css} and {@code custom.js}, when present in either, load on every site page after
 * the shipped ones. Both are read at startup (restart after changing them); the startup log lists what they override.
 */
@Component
public class CustomFiles {

    /** Template and static paths under this prefix always come from the shipped files. */
    public static final String PROTECTED = "admin/";
    static final String SITE_ASSETS = "site-ui";
    static final String STYLE = "custom.css";
    static final String SCRIPT = "custom.js";
    private static final Logger log = LoggerFactory.getLogger(CustomFiles.class);

    private final Path root;
    private final String packaged;
    private final ProtectedTemplates protectedTemplates = new ProtectedTemplates();
    private final boolean style;
    private final boolean script;

    public CustomFiles(@Value("${javaboard.custom.dir:./custom}") String dir,
                       @Value("${javaboard.custom.packaged:custom}") String packaged) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        this.packaged = packaged + "/";
        this.style = hasOwn(STYLE);
        this.script = hasOwn(SCRIPT);
    }

    public Path root() {
        return root;
    }

    public Path templates() {
        return root.resolve("templates");
    }

    public Path siteAssets() {
        return root.resolve("static").resolve(SITE_ASSETS);
    }

    /** Classpath prefix of the templates a site build packaged in the jar ({@code custom/templates/}). */
    public String packagedTemplates() {
        return packaged + "templates/";
    }

    /** Classpath location of the {@code /site-ui/} files a site build packaged in the jar ({@code custom/static/site-ui/}). */
    public String packagedSiteAssets() {
        return packaged + "static/" + SITE_ASSETS + "/";
    }

    private ClassPathResource packagedAsset(String name) {
        return new ClassPathResource(packagedSiteAssets() + name);
    }

    /** Whether this template always comes from the shipped files (an admin template or a fragment admin pages use). */
    public boolean isProtected(String template) {
        return protectedTemplates.covers(template);
    }

    /**
     * Whether this is an admin template javaboard does not ship, e.g. {@code admin/twocpu/hello}: a site build may add it
     * in the jar (the screen of its own admin menu); the custom folder never may, and no shipped admin screen is replaced.
     */
    public boolean isNewAdmin(String template) {
        return template.startsWith(PROTECTED) && !template.contains("..")
                && !new ClassPathResource("templates/" + template + ".html").exists();
    }

    /** Whether this {@code /site-ui/} file (path below it) always comes from the shipped files (an admin screen loads it; not a tab icon). */
    public boolean isProtectedAsset(String path) {
        return protectedTemplates.coversAsset(path);
    }

    /** Whether pages get the site's own copy of this {@code /site-ui/} file (path below it), from the folder or the jar. */
    public boolean hasOwn(String path) {
        return !isProtectedAsset(path)
                && (Files.isRegularFile(siteAssets().resolve(path)) || packagedAsset(path).exists());
    }

    /** Whether {@code custom/static/site-ui/custom.css} is there, in the folder or the jar (for the page head). */
    public boolean hasStyle() {
        return style;
    }

    /** The text of {@code custom.css}, the folder's before the jar's, or empty when there is none. */
    String styleText() {
        try {
            var file = siteAssets().resolve(STYLE);
            if (Files.isRegularFile(file)) {
                return Files.readString(file);
            }
            var inJar = packagedAsset(STYLE);
            return inJar.exists() ? inJar.getContentAsString(java.nio.charset.StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Whether {@code custom/static/site-ui/custom.js} is there, in the folder or the jar (for the page head). */
    public boolean hasScript() {
        return script;
    }

    /** Template names (without {@code .html}) among these files, admin ones included. */
    private static List<String> templateNames(List<String> files) {
        return files.stream().filter(name -> name.endsWith(".html"))
                .map(name -> name.substring(0, name.length() - ".html".length())).toList();
    }

    /** Files under this classpath prefix in every jar or folder of the classpath, as paths below it, sorted. */
    private static List<String> names(String prefix) {
        try {
            var names = new TreeSet<String>();
            for (var resource : new PathMatchingResourcePatternResolver().getResources("classpath*:" + prefix + "**/*")) {
                var url = resource.getURL().toString();
                var at = url.lastIndexOf("/" + prefix);
                if (resource.isReadable() && at >= 0 && !url.endsWith("/")) {
                    names.add(url.substring(at + prefix.length() + 1));
                }
            }
            return List.copyOf(names);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void report() {
        report("the jar (" + packaged + ")", names(packagedTemplates()), names(packagedSiteAssets()), true);
        if (!Files.isDirectory(root)) {
            log.info("Custom screens: none in the folder ({} does not exist)", root);
            return;
        }
        report(root.toString(), files(templates()), files(siteAssets()), false);
        if (Files.isDirectory(root.resolve("static").resolve("admin"))) {
            log.warn("Custom static files under {} are ignored: admin screens always use the shipped files",
                    root.resolve("static").resolve("admin"));
        }
    }

    private void report(String source, List<String> templateFiles, List<String> assets, boolean jar) {
        var templates = templateNames(templateFiles);
        if (templates.isEmpty() && assets.isEmpty()) {
            return;
        }
        log.info("Custom screens from {}: {} template(s), {} site file(s)", source,
                templates.stream().filter(name -> !isProtected(name) || jar && isNewAdmin(name)).count(), assets.size());
        for (var name : templates) {
            if (jar && isNewAdmin(name)) {
                log.info("  template {}.html (admin screen added)", name);
            } else if (isProtected(name)) {
                log.warn("Custom template {}.html is ignored: admin screens and the fragments they share ({}) always use the shipped files",
                        name, protectedTemplates.shared());
            } else {
                log.info("  template {}.html ({})", name,
                        new ClassPathResource("templates/" + name + ".html").exists() ? "overrides the shipped file" : "added");
            }
        }
        for (var name : assets) {
            if (isProtectedAsset(name)) {
                log.warn("Custom file /{}/{} is ignored: admin screens load it ({} always use the shipped files)",
                        SITE_ASSETS, name, protectedTemplates.assets());
                continue;
            }
            log.info("  /{}/{} ({})", SITE_ASSETS, name,
                    new ClassPathResource("static/" + SITE_ASSETS + "/" + name).exists() ? "overrides the shipped file" : "added");
        }
    }

    /** Files under {@code dir} as relative paths with {@code /}, sorted; empty when it does not exist. */
    private static List<String> files(Path dir) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile)
                    .map(path -> dir.relativize(path).toString().replace('\\', '/'))
                    .sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
