package com.javaboard.service.request;

import com.javaboard.domain.request.RequestKey;
import com.javaboard.domain.request.RequestKeyId;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.request.RequestKeyRepository;
import com.javaboard.service.system.JobLabel;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Does a member's request once however often it arrives. An app that got no answer (a lost connection, a slow server)
 * cannot tell whether its post was written; it sends the same request again with the same {@value #HEADER} header, and
 * gets the first one's answer instead of a second post. The key is written in the transaction of the work, so a refused
 * or failed request leaves no key and may be sent again, and the same request arriving meanwhile waits for the first.
 * Requests without the header are done as they come. Answers are kept {@link #KEEP}.
 */
@Component
public class RequestKeys {

    /** A random value of the app's for one request (e.g. a UUID); what is sent changed: a new value. */
    public static final String HEADER = "Idempotency-Key";

    /** The sentence about {@link #HEADER} in the API description of a request that takes it. */
    public static final String DOCS = " 답을 못 받아 다시 보낼 때 같은 " + HEADER + " 머리글을 보내면 한 번만 처리하고 처음 답을 줍니다"
            + "(영문·숫자·-·_ 16~64자, 내용을 바꾸면 새 값, 하루 동안 기억).";

    /** The {@code code} (409) for a key that was used for another request. */
    public static final String REUSED = "REQUEST_KEY_REUSED";

    static final Duration KEEP = Duration.ofDays(1);

    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{16,64}");

    private final RequestKeyRepository keys;
    private final EntityManager entityManager;
    private final TransactionTemplate transaction;
    private final JsonMapper json;

    public RequestKeys(RequestKeyRepository keys, EntityManager entityManager, TransactionTemplate transaction,
                       JsonMapper json) {
        this.keys = keys;
        this.entityManager = entityManager;
        this.transaction = transaction;
        this.json = json;
    }

    /**
     * Does {@code work} and returns its answer, or returns the answer the same request got before. Call it outside a
     * transaction; {@code work} joins the one made here.
     *
     * @param key     the {@link #HEADER} of the request, {@code null} for none
     * @param request what is asked and where, without personal data (e.g. {@code comment:free:12}, 200 characters)
     * @param answer  the type of the answer, a small record without personal data the member does not already see
     */
    public <T> T once(Long memberId, @Nullable String key, String request, Class<T> answer, Supplier<T> work) {
        if (key == null) {
            return work.get();
        }
        if (!KEY.matcher(key).matches()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, HEADER + "는 영문·숫자·-·_ 16~64자로 보내 주세요.");
        }
        var id = new RequestKeyId(memberId, key);
        try {
            return transaction.execute(status -> {
                take(id, request);
                var done = work.get();
                keys.answer(id, json.writeValueAsString(done));
                return done;
            });
        } catch (KeyTaken taken) {
            return before(id, request, answer);
        }
    }

    /** The row's primary key lets one request in; the same one arriving meanwhile waits here until the first is done. */
    private void take(RequestKeyId id, String request) {
        try {
            entityManager.persist(new RequestKey(id, request));
            entityManager.flush();
        } catch (PersistenceException taken) {
            throw new KeyTaken(taken);
        }
    }

    private <T> T before(RequestKeyId id, String request, Class<T> answer) {
        var row = keys.findById(id).orElseThrow(() ->
                new BusinessException(HttpStatus.CONFLICT, "같은 요청을 처리하고 있습니다. 잠시 뒤에 다시 해 주세요."));
        if (!row.getRequest().equals(request)) {
            throw new KeyReused();
        }
        return json.readValue(row.getAnswer(), answer);
    }

    @JobLabel("다시 보낸 요청 확인용 기록 지우기")
    @Scheduled(fixedDelayString = "${javaboard.app.cleanup-interval:6h}", initialDelayString = "${javaboard.app.cleanup-delay:10m}")
    @Transactional
    public void purge() {
        purgeBefore(Instant.now().minus(KEEP));
    }

    /** Deletes the keys written before {@code moment}; returns how many went. */
    @Transactional
    public int purgeBefore(Instant moment) {
        return keys.deleteBefore(moment);
    }

    private static final class KeyReused extends BusinessException {
        KeyReused() {
            super(HttpStatus.CONFLICT, "이미 다른 요청에 쓴 " + HEADER + "입니다.");
        }

        @Override
        public String getCode() {
            return REUSED;
        }
    }

    private static final class KeyTaken extends RuntimeException {
        KeyTaken(Throwable cause) {
            super(cause);
        }
    }
}
