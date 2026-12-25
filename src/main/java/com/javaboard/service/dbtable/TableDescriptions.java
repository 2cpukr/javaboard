package com.javaboard.service.dbtable;

import java.util.Map;

/**
 * What tables hold, in a few words, for the DB table screen. A module or site describes its own tables with a bean of
 * its own; a table nobody described is listed by its name only.
 */
public interface TableDescriptions {

    /** Table name (lower case) to description. */
    Map<String, String> descriptions();
}
