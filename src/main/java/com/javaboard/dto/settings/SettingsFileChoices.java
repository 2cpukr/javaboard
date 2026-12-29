package com.javaboard.dto.settings;

import java.util.List;

/** What the settings file screen offers to put in the file. {@code titleGroup} is the group the site's own title is in. */
public record SettingsFileChoices(List<Group> groups, String titleGroup, List<Part> parts) {

    /** A group of the settings screen ({@code id} 0 = 미분류) with how many of its settings can be in the file. */
    public record Group(long id, String name, int settings) {
    }

    public record Part(String key, String title, String note, boolean checked) {
    }
}
