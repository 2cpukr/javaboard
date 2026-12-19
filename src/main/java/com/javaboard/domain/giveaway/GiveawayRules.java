package com.javaboard.domain.giveaway;

import java.time.Instant;

/**
 * A giveaway's values fixed when it is made. {@code min*} are the author's conditions for applying ({@code null} =
 * none; at least one is set).
 *
 * @param costPoints what each winner pays
 * @param loserFee   what each other applicant pays, to the author
 * @param ladderResults a ladder's results, one per line and lane ({@code null} for the other ways)
 */
public record GiveawayRules(GiveawayMethod method, int winners, Instant startsAt, Instant endsAt, long costPoints,
                            long loserFee, Integer minJoinDays, Long minPoints, Integer minArticles,
                            Integer minComments, String ladderResults) {
}
