package com.javaboard.service.poll;

import com.javaboard.domain.poll.Poll;
import com.javaboard.domain.poll.PollOption;
import com.javaboard.domain.poll.PollSettings;
import com.javaboard.domain.poll.PollVote;
import com.javaboard.repository.poll.PollRepository;
import com.javaboard.repository.poll.PollVoteRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.stream.Collectors;

/** A copied post gets a copy of its poll: the same settings, options and members' choices (a moved poll keeps its votes). */
@Component
public class PollCopier {

    private final PollRepository polls;
    private final PollVoteRepository votes;

    public PollCopier(PollRepository polls, PollVoteRepository votes) {
        this.polls = polls;
        this.votes = votes;
    }

    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        polls.findByArticleId(event.sourceId()).ifPresent(poll -> {
            var copy = new Poll(event.target().getId(), event.copyId(), new PollSettings(poll.getTitle(),
                    poll.getStartsAt(), poll.getEndsAt(), poll.getMaxChoices(), poll.getResultVisibility()));
            copy.copiedFrom(poll);
            copy.addOptions(poll.getOptions().stream().map(PollOption::getLabel).toList());
            if (poll.isCloseNoticed()) {
                // The author was told of this close (or closed it by hand): the copy does not tell them again.
                copy.markCloseNoticed();
            }
            polls.saveAndFlush(copy);
            var options = new HashMap<Long, Long>();
            for (int i = 0; i < poll.getOptions().size(); i++) {
                options.put(poll.getOptions().get(i).getId(), copy.getOptions().get(i).getId());
            }
            for (var vote : votes.findByPollId(poll.getId())) {
                votes.save(new PollVote(copy.getId(), vote.getUserId(),
                        vote.getOptionIds().stream().map(options::get).collect(Collectors.toSet())));
            }
        });
    }
}
