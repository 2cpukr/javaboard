package com.javaboard.initializer.member;

import com.javaboard.dto.common.NicknameLook;
import com.javaboard.repository.member.UserProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gives every profile made before nickname keys (V91) its key ({@link NicknameLook#key}), a batch per transaction;
 * new profiles get one with their nickname. A profile whose key another already has (two old nicknames that read the
 * same) or whose nickname shows nothing keeps none: both members keep their nicknames, and nobody new can take either.
 * Nothing to do once all have one.
 */
@Component
public class NicknameKeyInitializer implements ApplicationRunner {

    static final int BATCH = 500;
    private static final Logger log = LoggerFactory.getLogger(NicknameKeyInitializer.class);

    private final UserProfileRepository profiles;
    private final TransactionTemplate transaction;

    public NicknameKeyInitializer(UserProfileRepository profiles, TransactionTemplate transaction) {
        this.profiles = profiles;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        long[] after = {0};
        while (Boolean.TRUE.equals(transaction.execute(status -> assignBatch(after)))) {
            // next batch
        }
    }

    /** Assigns one batch after {@code after[0]} and moves it on; whether there may be more. */
    private boolean assignBatch(long[] after) {
        var rows = profiles.findWithoutNicknameKey(after[0], PageRequest.of(0, BATCH));
        for (var row : rows) {
            var userId = (Long) row[0];
            after[0] = userId;
            var key = NicknameLook.key((String) row[1]);
            if (key.isEmpty() || profiles.existsByNicknameKey(key)) {
                log.warn("The nickname of member {} reads the same as another's or shows nothing; it keeps no nickname key",
                        userId);
            } else {
                profiles.assignNicknameKey(userId, key);
            }
        }
        return rows.size() == BATCH;
    }
}
