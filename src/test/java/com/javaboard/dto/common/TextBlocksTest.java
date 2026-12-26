package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

/** The output of a program pasted into a text stands in a box of its own; what people write and line up stays text. */
class TextBlocksTest {

    private static final String POOL = """
              pool: tank
             state: DEGRADED
            config:

                    NAME                        STATE     READ WRITE CKSUM
                    tank                        DEGRADED     0     0     0
                      ata-ST12000NM001G-1       FAULTED     12   184     0  too many errors

            errors: No known data errors""";

    private static final String SMART = """
            ID# ATTRIBUTE_NAME          FLAG     VALUE WORST THRESH TYPE      UPDATED  WHEN_FAILED RAW_VALUE
              5 Reallocated_Sector_Ct   0x0033   100   100   010    Pre-fail  Always       -       0
            197 Current_Pending_Sector  0x0012   100   100   000    Old_age   Always       -       8""";

    private static final String GPU = """
            +-----------------------------------------+------------------------+----------------------+
            | GPU  Name                 Persistence-M | Bus-Id          Disp.A | Volatile Uncorr. ECC |
            |=========================================+========================+======================|
            |   0  Tesla P40                      Off |   00000000:03:00.0 Off |                    0 |
            | N/A   34C    P8              9W /  250W |       0MiB /  24576MiB |      0%      Default |
            +-----------------------------------------+------------------------+----------------------+""";

    private static final String DISK_MARK = """
            [Read]
              SEQ    1MiB (Q=  8, T= 1):  7451.583 MB/s [   7106.4 IOPS] <  1124.59 us>
              RND    4KiB (Q= 32, T=16):  6012.332 MB/s [1467854.5 IOPS] <   348.45 us>""";

    /** "box: " or "text: " and what stands in it, block after block. */
    private static List<String> cut(String text) {
        return TextBlocks.of(text).stream().map(block -> (block.columns() ? "box: " : "text: ") + textOf(block)).toList();
    }

    private static String textOf(TextBlocks.Block block) {
        return block.parts().stream().map(LinkedText.Part::text).collect(Collectors.joining());
    }

    @ParameterizedTest
    @ValueSource(strings = {POOL, SMART, GPU, DISK_MARK})
    void theOutputOfAProgramStandsBetweenTheTextAroundIt(String output) {
        assertThat(cut("디스크가 이렇게 나옵니다.\n\n" + output + "\n\n\n바꿔야 할까요?\n감사합니다."))
                .containsExactly("text: 디스크가 이렇게 나옵니다.", "box: " + output, "text: 바꿔야 할까요?\n감사합니다.");
        assertThat(cut(output)).as("alone").containsExactly("box: " + output);
        assertThat(cut("이렇습니다.\r\n" + output.replace("\n", "\r\n"))).as("from Windows")
                .containsExactly("text: 이렇습니다.", "box: " + output);
    }

    @Test
    void koreanColumnHeadingsAndARemarkInARowArePartOfTheTable() {
        var table = """
                모델           코어     가격
                E5-2699 v4     22코어   15만
                E5-2697 v4     18코어   9만""";
        assertThat(cut("시세입니다.\n" + table)).containsExactly("text: 시세입니다.", "box: " + table);
        var remark = """
                NAME                        STATE     READ WRITE CKSUM
                ata-ST12000NM001G-1         FAULTED     12   184     0  <- 이거 바꿨습니다
                ata-ST12000NM001G-2         ONLINE       0     0     0""";
        assertThat(cut(remark)).containsExactly("box: " + remark);
    }

    @Test
    void severalOutputsEachHaveTheirBox() {
        assertThat(cut("바꾸기 전\n" + SMART + "\n바꾼 뒤\n" + DISK_MARK))
                .containsExactly("text: 바꾸기 전", "box: " + SMART, "text: 바꾼 뒤", "box: " + DISK_MARK);
    }

    @Test
    void anAddressInTheBoxIsALink() {
        var blocks = TextBlocks.of("NAME   LINK                    SIZE\nrack   https://example.com/a   42U\nnode   https://example.com/b   2U");
        assertThat(blocks).singleElement().satisfies(box -> {
            assertThat(box.columns()).isTrue();
            assertThat(box.parts().stream().map(LinkedText.Part::href).filter(Objects::nonNull))
                    .containsExactly("https://example.com/a", "https://example.com/b");
        });
    }

    /** Spaces people line up a list with, or type twice, and logs without columns: nothing changes. */
    @ParameterizedTest
    @ValueSource(strings = {
            "안녕하세요.   처음 글 올립니다.\n다름이 아니라    이번에 장비를 들였는데요.\n사진은   나중에   올리겠습니다.",
            "사양은 이렇습니다.\nCPU   : E5-2699 v4 x 2\nMB    : X10DRi-T\nRAM   : 32GB x 16\n감사합니다.",
            "R730xd   45만원\nR740     120만원\n택배비 별도입니다",
            "E5-2699 v4     15만\nE5-2697 v4     9만\nE5-2680 v4     3만",
            "sas3flash -list      목록 보기\nsas3flash -o -e 6    지우기(전원 끄지 말 것)",
            "I replaced the board last week.  It still fails.  Any idea?\nThe PSU was fine.  I tested it twice.  Thanks.",
            "-----------------------\n판매합니다  상태 좋습니다\n-----------------------",
            "[    1.234567] mpt3sas_cm0: LSISAS3416: FWVersion(17.00.01.00)\n[ 8401.331905] sd 0:0:3:0: [sdd] tag#12 FAILED",
            "Dec  6 03:14:11 pve kernel: EDAC MC0: 1 CE memory read error\nDec  6 03:14:19 pve kernel: EDAC MC0: 1 CE",
            "Architecture:            x86_64\nCPU(s):                  88",
            "Model\tQty\tPrice\nGold 6248\t2\t150000\nM393A8G40MB2\t16\t85000",
            "한 줄은 상자가 아닙니다\nMem:           503Gi       412Gi        12Gi",
            "  앞뒤 빈칸과\n\n\n빈 줄도 그대로  "})
    void everythingElseStaysAsItWasWritten(String text) {
        assertThat(cut(text)).containsExactly("text: " + text);
    }

    @Test
    void nothingIsNoBlock() {
        assertThat(TextBlocks.of(null)).isEmpty();
        assertThat(TextBlocks.of("")).isEmpty();
    }

    /** Written on purpose to be slow or to run out of stack, a text is still cut at once. */
    @Test
    void aVeryLongTextIsCutAtOnce() {
        assertTimeout(Duration.ofSeconds(5), () -> {
            assertThat(TextBlocks.of("a  b  c\n".repeat(100_000))).hasSize(1);
            assertThat(TextBlocks.of("a  b  c\nd  e  f\n가\n".repeat(30_000))).hasSize(60_000);
            assertThat(TextBlocks.of(" ".repeat(300_000) + "가")).hasSize(1);
            assertThat(TextBlocks.of("a" + " ".repeat(300_000) + "\n\n" + "가  ".repeat(100_000))).hasSize(1);
        });
    }
}
