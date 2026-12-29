package com.javaboard.dto.board;

import java.util.Map;
import java.util.function.UnaryOperator;

/** A form whose text may hold web addresses: affiliate links in it are replaced before it is saved ({@code ProductLinks}). */
public interface HoldsLinks {

    /** Puts every text of the form that may hold an address through {@code change}. */
    void changeLinks(UnaryOperator<String> change);

    /** The addresses the site changed before saving: as written → as stored, for the board's log. */
    Map<String, String> changedLinks();
}
