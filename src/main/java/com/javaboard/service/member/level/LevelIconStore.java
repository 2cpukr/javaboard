package com.javaboard.service.member.level;

import com.javaboard.service.storage.PublicImageStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;

/**
 * Member level icons and members' nickname icons ({@link PublicImageStore}) in {@code javaboard.member-level.icon-dir}, up to
 * {@code javaboard.member-level.max-icon-size}, served at {@code /level-icons/<name>}.
 */
@Component
public class LevelIconStore extends PublicImageStore {

    public static final String URL_PREFIX = "/level-icons/";

    public LevelIconStore(@Value("${javaboard.member-level.icon-dir:./data/level-icons}") Path directory,
                          @Value("${javaboard.member-level.max-icon-size:200KB}") DataSize maxSize) {
        super(directory, maxSize, URL_PREFIX);
    }

    /** Where an icon of this store is shown from ({@code null} for none). */
    public static String url(String iconFile) {
        return iconFile == null ? null : URL_PREFIX + iconFile;
    }
}
