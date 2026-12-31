package com.javaboard.service.point;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.point.WriteCost;
import com.javaboard.service.board.ArticleSavedEvent;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/** What writing a post gives or takes: the board's score or a {@link WritePointRule}'s, unless a {@link WritePayment} pays. */
@Component
public class WritePoints {

    private final PointSettings settings;
    private final BoardPointSettingsService boards;
    private final List<WritePointRule> rules;
    private final List<WritePayment> payments;

    public WritePoints(PointSettings settings, BoardPointSettingsService boards, List<WritePointRule> rules,
                       List<WritePayment> payments) {
        this.settings = settings;
        this.boards = boards;
        this.rules = rules;
        this.payments = payments;
    }

    /** The points the member gets for the post just written, negative to take them; 0 when it was paid for otherwise. */
    int charge(ArticleSavedEvent event) {
        int points = of(event.board(), event.form());
        return points < 0 && payments.stream().anyMatch(payment -> payment.pays(event, -points)) ? 0 : points;
    }

    /** What a {@link WritePayment} says about writing this post; empty when there is none, or the post takes no points. */
    public Optional<WriteCost> note(Board board, Long memberId, ArticleForm form) {
        if (payments.isEmpty() || memberId == null) {
            return Optional.empty();
        }
        int points = of(board, form);
        return points >= 0 ? Optional.empty()
                : payments.stream().flatMap(payment -> payment.note(board, memberId, -points).stream()).findFirst();
    }

    private int of(Board board, ArticleForm form) {
        if (!settings.enabled()) {
            return 0;
        }
        var own = boards.rules(board.getId());
        return !own.enabled() ? 0 : rules.stream().map(rule -> rule.points(board, form, own.write()))
                .filter(OptionalInt::isPresent).mapToInt(OptionalInt::getAsInt).findFirst().orElse(own.write());
    }
}
