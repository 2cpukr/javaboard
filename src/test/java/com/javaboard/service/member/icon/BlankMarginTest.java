package com.javaboard.service.member.icon;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What {@link BlankMargin} cuts off a nickname icon, and what it leaves. */
class BlankMarginTest {

    private static final Color CLEAR = new Color(0, 0, 0, 0);

    /** A 100×40 ground with a 60×20 block at 10, 5. */
    private static BufferedImage picture(Color ground, Color block) {
        var picture = new BufferedImage(100, 40, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 40; y++) {
            for (int x = 0; x < 100; x++) {
                picture.setRGB(x, y, (x >= 10 && x < 70 && y >= 5 && y < 25 ? block : ground).getRGB());
            }
        }
        return picture;
    }

    private static List<Integer> size(BufferedImage picture) {
        return List.of(picture.getWidth(), picture.getHeight());
    }

    @Test
    void aTransparentOrWhiteMarginIsCutOffOnEverySide() {
        for (var ground : List.of(CLEAR, Color.WHITE, new Color(250, 252, 249), new Color(0, 0, 0, 5))) {
            var cut = BlankMargin.cut(picture(ground, Color.BLUE));
            assertThat(size(cut)).as(ground.toString()).containsExactly(60, 20);
            assertThat(cut.getRGB(0, 0)).isEqualTo(Color.BLUE.getRGB());
            assertThat(BlankMargin.cut(cut)).as("only once").isSameAs(cut);
        }
    }

    @Test
    void aColouredGroundAndWhiteLettersStay() {
        var label = picture(Color.BLUE, Color.WHITE);
        assertThat(BlankMargin.cut(label)).isSameAs(label);
        assertThat(size(BlankMargin.cut(picture(CLEAR, Color.WHITE)))).as("white letters").containsExactly(60, 20);
    }

    @Test
    void aPictureThatShowsNothingStaysAsItIs() {
        for (var ground : List.of(CLEAR, Color.WHITE)) {
            var empty = picture(ground, ground);
            assertThat(BlankMargin.cut(empty)).isSameAs(empty);
        }
    }
}
