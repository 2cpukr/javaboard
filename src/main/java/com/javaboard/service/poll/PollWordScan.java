package com.javaboard.service.poll;

import com.javaboard.repository.poll.PollRepository;
import com.javaboard.service.board.PostWordScans;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Limit;

/** Poll questions, then poll choices, for the administrator's word search; a hit opens the poll's post. */
@Configuration(proxyBeanMethods = false)
public class PollWordScan {

    @Bean
    WordScanSource pollTextWordScan(PollRepository polls) {
        return PostWordScans.source("poll", "투표", 25, "",
                (before, size) -> polls.findQuestionsBefore(before, Limit.of(size)),
                (before, size) -> polls.findChoicesBefore(before, Limit.of(size)));
    }
}
