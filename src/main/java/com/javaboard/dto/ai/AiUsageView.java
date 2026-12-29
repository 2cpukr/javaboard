package com.javaboard.dto.ai;

import com.javaboard.domain.ai.AiUsageDay;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/** The calls to the AIs in a period: all together, by AI (dearest first) and by day (newest first). */
public record AiUsageView(Sum total, List<Row> services, List<Row> days) {

    /** Calls added up; {@code costMicros} is the estimated cost in millionths of a dollar. */
    public record Sum(long calls, long failures, long inputTokens, long outputTokens, long costMicros) {

        private static final Sum NONE = new Sum(0, 0, 0, 0, 0);

        private Sum plus(Sum other) {
            return new Sum(calls + other.calls, failures + other.failures, inputTokens + other.inputTokens,
                    outputTokens + other.outputTokens, costMicros + other.costMicros);
        }

        public long tokens() {
            return inputTokens + outputTokens;
        }

        /** As dollars, to a tenth of a cent. */
        public String cost() {
            return String.format(Locale.ROOT, "$%,.3f", costMicros / 1_000_000.0);
        }
    }

    /** {@code day} is {@code null} for an AI's sum of the period. */
    public record Row(LocalDate day, String service, Sum sum) {
    }

    public static AiUsageView of(List<AiUsageDay> rows, UnaryOperator<String> nameOf) {
        var days = rows.stream().map(row -> new Row(row.getUsageDate(), nameOf.apply(row.getService()), new Sum(row.getCalls(),
                row.getFailures(), row.getInputTokens(), row.getOutputTokens(), row.getCostMicros()))).toList();
        var services = new LinkedHashMap<String, Sum>();
        days.forEach(row -> services.merge(row.service(), row.sum(), Sum::plus));
        return new AiUsageView(days.stream().map(Row::sum).reduce(Sum.NONE, Sum::plus),
                services.entrySet().stream().map(entry -> new Row(null, entry.getKey(), entry.getValue()))
                        .sorted((a, b) -> Long.compare(b.sum().costMicros(), a.sum().costMicros())).toList(), days);
    }
}
