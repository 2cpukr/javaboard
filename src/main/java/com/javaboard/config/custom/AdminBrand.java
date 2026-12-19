package com.javaboard.config.custom;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The brand at the top left of the admin screens and on the admin sign-in pages ({@code admin/layout},
 * {@code admin/sign-in}). javaboard shows its own; a site build may put its own in the jar as
 * {@code custom/templates/admin/site-brand.html} with a fragment {@code brand(dark)} ({@code dark}: on the sign-in
 * pages' dark background). As every admin template a site adds, only the jar may ship it (never the custom folder,
 * {@link CustomFiles#isNewAdmin}), so an admin screen cannot be changed after the build. The fragment may use the
 * admin CSS classes and the site's own {@code /site-ui/} images.
 */
@Component("adminBrand")
public class AdminBrand {

    public static final String TEMPLATE = "admin/site-brand";

    private final boolean custom;

    public AdminBrand(CustomFiles files) {
        this.custom = files.isNewAdmin(TEMPLATE)
                && new ClassPathResource(files.packagedTemplates() + TEMPLATE + ".html").exists();
    }

    /** Whether the site build ships its own brand. */
    public boolean custom() {
        return custom;
    }
}
