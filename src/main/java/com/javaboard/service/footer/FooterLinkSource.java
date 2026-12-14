package com.javaboard.service.footer;

import java.util.List;

/**
 * A module's links in the site footer (policy documents, the point policy, …). A new link is one more bean implementing
 * this; {@link SiteFooter} gathers them in order. Return none to hide a link (e.g. while its feature is off).
 */
public interface FooterLinkSource {

    List<FooterLink> footerLinks();
}
