package com.javaboard.service.analytics.google;

import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A report of the Data API: what is asked for, and the rows of its answer. */
final class Report {

    private Report() {
    }

    /** One row: the dimensions' values and the metrics' numbers, in the order they were asked for. */
    record Row(List<String> names, List<Double> numbers) {

        String name(int at) {
            return names.get(at);
        }

        long number(int at) {
            return Math.round(numbers.get(at));
        }
    }

    /** The {@code limit} rows with the most of the first metric, of the whole days {@code from}~{@code to} days ago. */
    static Map<String, Object> top(int days, int limit, List<String> dimensions, String... metrics) {
        var request = of(List.of(range("now", days, 1)), dimensions, metrics);
        request.put("orderBys", List.of(Map.of("metric", Map.of("metricName", metrics[0]), "desc", true)));
        request.put("limit", String.valueOf(limit));
        return request;
    }

    static Map<String, Object> of(List<Map<String, String>> ranges, List<String> dimensions, String... metrics) {
        var request = new LinkedHashMap<String, Object>();
        request.put("dateRanges", ranges);
        request.put("dimensions", dimensions.stream().map(name -> Map.of("name", name)).toList());
        request.put("metrics", List.of(metrics).stream().map(name -> Map.of("name", name)).toList());
        return request;
    }

    /** Days ago in the property's own time zone, both included. */
    static Map<String, String> range(String name, int from, int to) {
        return Map.of("name", name, "startDate", from + "daysAgo", "endDate", to + "daysAgo");
    }

    static List<Row> rows(JsonNode report) {
        return report.path("rows").values().stream().map(row -> new Row(
                row.path("dimensionValues").values().stream().map(value -> value.path("value").asString("")).toList(),
                row.path("metricValues").values().stream().map(value -> number(value.path("value").asString(""))).toList())).toList();
    }

    private static double number(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
