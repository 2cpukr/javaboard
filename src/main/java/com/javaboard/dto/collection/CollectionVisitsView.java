package com.javaboard.dto.collection;

import java.time.LocalDate;
import java.util.List;

/**
 * What a member sees of the visits to their collection: numbers only.
 *
 * @param month      people of the last 30 days, each day's added up
 * @param monthBots  robots' requests of the last 30 days
 * @param posts      the collection's posts someone or a robot opened in the last 30 days, the most opened first
 * @param otherSites how many sites are together in {@code otherVisits}; 0 when they are not known apart
 */
public record CollectionVisitsView(long today, long yesterday, long month, long monthBots, Chart chart,
                                   List<PostRow> posts, List<Source> sources, int otherSites, long otherVisits,
                                   List<Bot> bots) {

    /** @param range the chosen one of {@code ranges} */
    public record Chart(String range, List<Range> ranges, List<Bar> bars) {
    }

    public record Range(String id, String label) {
    }

    /**
     * A day's or month's bar, its places in percent of the chart.
     *
     * @param axis   whether its label is written below
     * @param marked whether its number is written above (the highest and the last)
     * @param anchor how its texts sit on {@code textX}: {@code start}, {@code middle} or {@code end}
     */
    public record Bar(String label, long visits, double x, double y, boolean axis, boolean marked, String anchor, double textX) {
    }

    /** @param bots which robots opened it and how often; {@code null} when robots may not read it */
    public record PostRow(String title, String path, long people, String bots) {
    }

    /** @param name {@code null} when unknown; @param here whether it is this site */
    public record Source(String name, boolean here, long visits) {
    }

    public record Bot(String name, long visits, LocalDate last) {
    }
}
