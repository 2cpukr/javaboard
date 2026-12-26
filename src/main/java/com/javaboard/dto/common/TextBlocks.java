package com.javaboard.dto.common;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Plain text cut into the output of a program that stands in columns by its spaces ({@code zpool status}, {@code
 * nvidia-smi}, {@code smartctl}) and the text around it. Only letters of one width keep such columns in line, so pages show
 * them in a box (fragments/linked-text.html); the rest stays as it was written.
 * <p>
 * Output is a run of lines without Korean with at least {@value #FEWEST} rows of three columns or more; the lines between
 * and around those rows ({@code pool: tank}, an empty line) are part of it, as is a row of Korean, such as the names over
 * the columns. A list of names and values has two columns and stays text ("R730xd   45만원").
 */
public final class TextBlocks {

    /** Lines in columns, or text; either way with its web addresses cut out. */
    public record Block(boolean columns, List<LinkedText.Part> parts) {
    }

    private static final int FEWEST = 2;
    /** Spaces between two columns, but not the two after a sentence or those in a kernel log's brackets ("[    1.2345]"). */
    private static final Pattern GAP = Pattern.compile("(?<=[^\\s\\[(.!?]) {2,}(?=\\S)");
    private static final Pattern KOREAN = Pattern.compile("\\p{IsHangul}");

    private TextBlocks() {
    }

    public static List<Block> of(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        var blocks = new ArrayList<Block>();
        if (text.contains("  ")) {
            cut(text.lines().toList(), blocks);
        }
        return blocks.isEmpty() ? List.of(new Block(false, LinkedText.of(text))) : blocks;
    }

    /** Adds the blocks of the lines; none when there is no output among them. */
    private static void cut(List<String> lines, List<Block> blocks) {
        int added = 0;
        for (int from = 0; from < lines.size(); from++) {
            int start = from;
            int rows = 0;
            // On to the next line of Korean text.
            while (from < lines.size() && (columned(lines.get(from)) || !KOREAN.matcher(lines.get(from)).find())) {
                rows += rowOfOutput(lines.get(from)) ? 1 : 0;
                from++;
            }
            if (rows >= FEWEST) {
                add(false, lines.subList(added, start), blocks);
                add(true, lines.subList(start, from), blocks);
                added = from;
            }
        }
        if (added > 0) {
            add(false, lines.subList(added, lines.size()), blocks);
        }
    }

    /** The lines without the empty ones around them: the box stands apart from the text by itself. */
    private static void add(boolean columns, List<String> lines, List<Block> blocks) {
        int from = 0;
        int to = lines.size();
        while (from < to && lines.get(from).isBlank()) {
            from++;
        }
        while (from < to && lines.get(to - 1).isBlank()) {
            to--;
        }
        if (from < to) {
            blocks.add(new Block(columns, LinkedText.of(String.join("\n", lines.subList(from, to)))));
        }
    }

    /** Three columns or more. */
    private static boolean columned(String line) {
        var gaps = GAP.matcher(line);
        return gaps.find() && gaps.find();
    }

    /** In columns, with no more Korean than a remark of someone's among them. */
    private static boolean rowOfOutput(String line) {
        long letters = line.codePoints().filter(Character::isLetterOrDigit).count();
        return letters > 0 && KOREAN.matcher(line).results().count() * 3 <= letters && columned(line);
    }
}
