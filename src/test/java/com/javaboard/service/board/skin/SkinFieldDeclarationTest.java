package com.javaboard.service.board.skin;

import com.javaboard.domain.board.ExtraColumn;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A skin field must sit in a column of its kind, and a skin uses each name and spare column once; a skin's settings are
 * read from their stored lines with defaults for anything missing, unknown or out of range.
 */
class SkinFieldDeclarationTest {

    private static BoardSkin skin(String id, List<SkinField> fields) {
        return new BoardSkin() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public String label() {
                return id;
            }

            @Override
            public String listFragment() {
                return "board/skins/basic :: list";
            }

            @Override
            public List<SkinField> fields() {
                return fields;
            }
        };
    }

    @Test
    void aFieldSitsInAColumnOfItsKind() {
        assertThat(SkinField.number("price", "가격", ExtraColumn.NUMBER_2).kind()).isEqualTo(ExtraColumn.Kind.NUMBER);
        assertThatThrownBy(() -> SkinField.number("price", "가격", ExtraColumn.TEXT_1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SkinField.date("closes", "마감", ExtraColumn.NUMBER_1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SkinField.text("Bad-Name", "이름", ExtraColumn.TEXT_1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SkinField.text("long", "긴 칸", ExtraColumn.TEXT_1).maxLength(256))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSkinUsesEachNameAndColumnOnce() {
        var basic = skin("basic", List.of());
        var good = skin("market", List.of(SkinField.text("region", "지역", ExtraColumn.TEXT_1),
                SkinField.number("price", "가격", ExtraColumn.NUMBER_1)));
        assertThat(new BoardSkins(List.of(basic, good)).of("market").fields()).hasSize(2);
        var sameColumn = skin("bad", List.of(SkinField.text("region", "지역", ExtraColumn.TEXT_1),
                SkinField.text("city", "도시", ExtraColumn.TEXT_1)));
        assertThatThrownBy(() -> new BoardSkins(List.of(basic, sameColumn))).isInstanceOf(IllegalStateException.class);
        var sameName = skin("bad", List.of(SkinField.text("region", "지역", ExtraColumn.TEXT_1),
                SkinField.text("region", "지역 둘", ExtraColumn.TEXT_2)));
        assertThatThrownBy(() -> new BoardSkins(List.of(basic, sameName))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void skinSettingsReadTheirStoredValuesOrTheirDefaults() {
        var options = List.of(SkinOption.number("feePercent", "수수료", 0, 100, 10),
                SkinOption.number("maxReward", "최대", 1, 1000, 500));
        var read = SkinOptionValues.read(options, "maxReward=800\nfeePercent=abc\nother=3");
        assertThat(read.number("feePercent")).isEqualTo(10);
        assertThat(read.number("maxReward")).isEqualTo(800);
        assertThat(SkinOptionValues.read(options, "maxReward=5000").number("maxReward")).isEqualTo(500);
        var defaults = SkinOptionValues.read(options, null);
        assertThat(defaults.number("feePercent")).isEqualTo(10);
        assertThat(defaults.number("maxReward")).isEqualTo(500);
        var values = new java.util.LinkedHashMap<String, Long>();
        values.put("feePercent", 10L);
        values.put("maxReward", 800L);
        assertThat(SkinOptionValues.text(values)).isEqualTo("feePercent=10\nmaxReward=800");
        assertThatThrownBy(() -> SkinOption.number("fee", "수수료", 0, 100, 101)).isInstanceOf(IllegalArgumentException.class);

        var twice = new BoardSkin() {
            @Override
            public String id() {
                return "twice";
            }

            @Override
            public String label() {
                return "twice";
            }

            @Override
            public String listFragment() {
                return "board/skins/basic :: list";
            }

            @Override
            public List<SkinOption> options() {
                return List.of(options.get(0), options.get(0));
            }
        };
        assertThatThrownBy(() -> new BoardSkins(List.of(skin("basic", List.of()), twice)))
                .isInstanceOf(IllegalStateException.class);
    }
}
