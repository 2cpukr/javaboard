package com.javaboard.service.aiuse;

import java.util.Set;

/** A feature that sends the posts of chosen boards to an AI outside; named under the privacy policy ({@link AiBoards}). */
public interface AiBoardUse {

    /** Its place among the others. */
    int order();

    /** What it is called to members, e.g. "광고 글 찾기". */
    String name();

    /** The boards whose posts it sends now; empty while it cannot ask any AI. */
    Set<Long> boardIds();
}
