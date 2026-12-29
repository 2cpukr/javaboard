package com.javaboard.service.common;

import com.javaboard.service.common.Arrangement.Group;
import com.javaboard.service.common.ArrangementChanges.Change;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** An arrangement from another site: what of it fits here, and what administrators are told it changes. */
class ArrangementTest {

    private static final Arrangement NOW = new Arrangement(
            List.of(new Group("가", List.of("a1", "a2", "a3")), new Group("나", List.of("b1", "b2")), new Group("다", List.of("c1"))),
            List.of("x"));

    @Test
    void itemsOfTheOtherSiteAreLeftOutAndOnesOnlyHereStayInPlace() {
        var wanted = new Arrangement(List.of(new Group("나", List.of("b2", "elsewhere", "a1")), new Group("가", List.of("a3")),
                new Group("남의 것", List.of("elsewhere2")), new Group("빈 그룹", List.of())), List.of());

        var target = wanted.fitting(NOW);

        assertThat(target.groups()).containsExactly(new Group("나", List.of("b1", "b2", "a1")), new Group("가", List.of("a2", "a3")),
                new Group("빈 그룹", List.of()), new Group("다", List.of("c1")));
        assertThat(target.ungrouped()).containsExactly("x");
        assertThat(wanted.fitting(target)).as("applied once, it changes nothing more").isEqualTo(target);
    }

    @Test
    void onlyWhatReallyMovesIsTold() {
        assertThat(changes(new Group("다", List.of("c1")), new Group("가", List.of("a1", "a2", "a3")), new Group("나", List.of("b1", "b2"))))
                .containsExactly(new Change("다", "3번째", "1번째"));
        assertThat(changes(new Group("가", List.of("a1", "a2")), new Group("나", List.of("b2", "b1", "a3")), new Group("다", List.of("c1"))))
                .containsExactly(new Change("a3", "가", "나"), new Change("나", null, "안의 순서"));
    }

    @Test
    void aGroupWithANewNameIsOneChange() {
        assertThat(changes(new Group("새 이름", List.of("a1", "a2", "a3")), new Group("나", List.of("b1", "b2", "c1"))))
                .containsExactly(new Change("그룹 이름", "가", "새 이름"), new Change("없어지는 그룹", null, "다"), new Change("c1", "다", "나"));
        assertThat(ArrangementChanges.between(NOW, NOW, Function.identity())).isEmpty();
    }

    private static List<Change> changes(Group... groups) {
        return ArrangementChanges.between(NOW, new Arrangement(List.of(groups), List.of("x")), Function.identity());
    }
}
