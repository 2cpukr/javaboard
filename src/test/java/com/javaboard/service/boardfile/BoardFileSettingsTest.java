package com.javaboard.service.boardfile;

import com.javaboard.dto.board.BoardRequest;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** A setting added to the board dialog goes into the settings file, or is named as the board's own. */
class BoardFileSettingsTest {

    @Test
    void everyFieldOfTheBoardDialogIsInTheFileOrTheBoardsOwn() {
        assertThat(Stream.concat(BoardFileSettings.LABELS.keySet().stream(), BoardFileSettings.OWN.stream()))
                .containsExactlyInAnyOrderElementsOf(Arrays.stream(BoardRequest.class.getRecordComponents())
                        .map(RecordComponent::getName).toList());
    }
}
