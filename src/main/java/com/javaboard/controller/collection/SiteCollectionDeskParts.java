package com.javaboard.controller.collection;

import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionPicks;
import com.javaboard.service.collection.theme.ThemeImport;
import org.springframework.stereotype.Component;

/** What both controllers of a site collection's screen work with ({@link SiteCollectionDeskController}). */
@Component
public record SiteCollectionDeskParts(SiteCollectionDeskPage page, SiteCollectionDesk desk, SiteCollectionPicks picks,
                                      CollectionImages images, CollectionFooters footers, ThemeImport themes) {
}
