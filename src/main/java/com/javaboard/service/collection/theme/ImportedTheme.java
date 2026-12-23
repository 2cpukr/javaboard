package com.javaboard.service.collection.theme;

import java.io.Serializable;
import java.util.List;

/**
 * An imported theme's colours to choose from (밝은 색, 어두운 색), as found and as they would be saved.
 *
 * @param address the theme's address when it was imported by one, else {@code null}
 */
public record ImportedTheme(String address, List<Choice> choices) implements Serializable {

    /** {@code readable}: {@code found} with text that did not show put right ({@link CollectionPalette#readable}). */
    public record Choice(String label, CollectionPalette found, CollectionPalette readable) implements Serializable {

        static Choice of(CollectionPalette found) {
            return new Choice(found.dark() ? "어두운 색" : "밝은 색", found, found.readable());
        }

        public boolean changed() {
            return !found.equals(readable);
        }
    }

    static ImportedTheme of(String address, List<CollectionPalette> palettes) {
        return new ImportedTheme(address, palettes.stream().map(Choice::of).toList());
    }
}
