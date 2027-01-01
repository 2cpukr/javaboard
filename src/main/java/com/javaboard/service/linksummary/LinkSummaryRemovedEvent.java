package com.javaboard.service.linksummary;

/** An author took what is told of a link off their own post; published in that transaction. */
record LinkSummaryRemovedEvent(Long articleId, String addressKey) {
}
