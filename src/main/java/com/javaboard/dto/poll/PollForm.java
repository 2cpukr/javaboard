package com.javaboard.dto.poll;

import com.javaboard.dto.common.VisibleText;
import com.javaboard.domain.poll.PollResultVisibility;
import com.javaboard.dto.common.PlainText;
import com.javaboard.dto.common.ShownValues;
import com.javaboard.service.wordfilter.NoBannedWords;
import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

/**
 * The poll form (make and edit). Times are {@code yyyy-MM-ddTHH:mm} in the service time zone (an
 * {@code <input type="datetime-local">}); an empty start means now. Empty option boxes are left out. Once only
 * the end may change ({@code PollEditing.locked}) only {@code endsAt} counts. {@code shown} is the mark of the stored poll the edit page was opened with
 * ({@link ShownValues}).
 */
public class PollForm {

    public static final int MIN_OPTIONS = 2;
    public static final int MAX_OPTIONS = 10;
    /** Option boxes the form shows. */
    public static final int OPTION_BOXES = MAX_OPTIONS;

    @VisibleText(message = "투표 제목을 입력하세요.")
    @Size(max = 100, message = "투표 제목은 100자 이하로 입력하세요.")
    @PlainText(message = "투표 제목에 줄바꿈이나 제어 문자는 넣을 수 없습니다.")
    @NoBannedWords
    private String title;

    private String startsAt;

    private String endsAt;

    private List<@Size(max = 100, message = "투표 항목은 100자 이하로 입력하세요.")
            @PlainText(message = "투표 항목에 줄바꿈이나 제어 문자는 넣을 수 없습니다.") @NoBannedWords String> options = new ArrayList<>();

    /** false: one option; true: up to {@link #maxChoices}. */
    private boolean multiple;

    private Integer maxChoices;

    @NotNull(message = "결과 공개 방법을 선택하세요.")
    private PollResultVisibility resultVisibility = PollResultVisibility.AFTER_VOTE;

    private String shown;

    public PollForm() {
    }

    /** For code and tests; JSON (the member app) fills the form through its setters like the web form. */
    @JsonCreator(mode = JsonCreator.Mode.DISABLED)
    public PollForm(String title, String startsAt, String endsAt, List<String> options, int maxChoices,
                    PollResultVisibility resultVisibility) {
        this.title = title;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        setOptions(options);
        this.multiple = maxChoices > 1;
        this.maxChoices = maxChoices > 1 ? maxChoices : null;
        this.resultVisibility = resultVisibility;
    }

    /** Takes every value but the end from {@code stored} (only the end may change). */
    public void keepAllButEnd(PollForm stored) {
        title = stored.title;
        startsAt = stored.startsAt;
        setOptions(stored.options);
        multiple = stored.multiple;
        maxChoices = stored.maxChoices;
        resultVisibility = stored.resultVisibility;
    }

    /** The mark of these values, for {@code shown}. */
    public String mark() {
        return ShownValues.mark(title, startsAt, endsAt, options, multiple, maxChoices, resultVisibility);
    }

    /** The typed options, without empty boxes, trimmed. */
    public List<String> filledOptions() {
        return options.stream().filter(option -> option != null && !option.isBlank()).map(String::strip).toList();
    }

    /** The options padded with empty boxes up to {@link #OPTION_BOXES}, for the form. */
    public List<String> optionBoxes() {
        var boxes = new ArrayList<>(options);
        while (boxes.size() < OPTION_BOXES) {
            boxes.add("");
        }
        return boxes;
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title == null ? null : title.strip(); }
    public String getStartsAt() { return startsAt; }
    public void setStartsAt(String startsAt) { this.startsAt = startsAt; }
    public String getEndsAt() { return endsAt; }
    public void setEndsAt(String endsAt) { this.endsAt = endsAt; }
    public List<String> getOptions() { return options; }
    public void setOptions(List<String> options) {
        this.options = options == null ? new ArrayList<>() : new ArrayList<>(options.subList(0, Math.min(options.size(), OPTION_BOXES)));
    }
    public boolean isMultiple() { return multiple; }
    public void setMultiple(boolean multiple) { this.multiple = multiple; }
    public Integer getMaxChoices() { return maxChoices; }
    public void setMaxChoices(Integer maxChoices) { this.maxChoices = maxChoices; }
    public PollResultVisibility getResultVisibility() { return resultVisibility; }
    public void setResultVisibility(PollResultVisibility resultVisibility) { this.resultVisibility = resultVisibility; }
    public String getShown() { return shown; }
    public void setShown(String shown) { this.shown = shown; }
}
