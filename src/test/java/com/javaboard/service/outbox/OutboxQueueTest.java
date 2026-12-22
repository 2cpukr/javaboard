package com.javaboard.service.outbox;

import com.javaboard.domain.outbox.OutboxJob;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.outbox.OutboxJobRepository;
import com.javaboard.service.system.AdminAlerts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.domain.Limit;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Each kind of message has a line of its own: a mail goes out while hundreds of pushes still wait, pushes go out
 * several at once (never more than their handler says), and each message is sent once. The queue's table is a map here.
 */
class OutboxQueueTest {

    private final Map<Long, OutboxJob> waiting = new ConcurrentSkipListMap<>();
    private final Map<Long, Boolean> claimed = new ConcurrentSkipListMap<>();
    private final AtomicLong ids = new AtomicLong();
    private final OutboxJobRepository jobs = mock(OutboxJobRepository.class);
    private OutboxQueue queue;

    @BeforeEach
    void table() {
        when(jobs.save(any())).thenAnswer(call -> {
            OutboxJob job = call.getArgument(0);
            ReflectionTestUtils.setField(job, "id", ids.incrementAndGet());
            waiting.put(job.getId(), job);
            return job;
        });
        when(jobs.findDue(anyString(), any(), any(), any())).thenAnswer(call -> waiting.values().stream()
                .filter(job -> job.getKind().equals(call.getArgument(0)) && !claimed.containsKey(job.getId()))
                .limit(call.<Limit>getArgument(3).max()).toList());
        when(jobs.claim(anyLong(), any(), any()))
                .thenAnswer(call -> claimed.putIfAbsent(call.<Long>getArgument(0), true) == null ? 1 : 0);
        when(jobs.deleteJob(anyLong())).thenAnswer(call -> waiting.remove(call.<Long>getArgument(0)) == null ? 0 : 1);
    }

    @AfterEach
    void stop() {
        queue.destroy();
    }

    private static OutboxHandler handler(String kind, int atOnce, Consumer<String> send) {
        return new OutboxHandler() {
            @Override
            public String kind() {
                return kind;
            }

            @Override
            public int atOnce() {
                return atOnce;
            }

            @Override
            public void send(String payload) {
                send.accept(payload);
            }
        };
    }

    private void queue(OutboxHandler... handlers) {
        var beans = new StaticListableBeanFactory();
        for (var handler : handlers) {
            beans.addBean(handler.kind(), handler);
        }
        var transactions = mock(PlatformTransactionManager.class);
        queue = new OutboxQueue(jobs, beans.getBeanProvider(OutboxHandler.class), new TransactionTemplate(transactions),
                new NewTransaction(transactions), mock(AdminAlerts.class), true);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aMailGoesOutWhilePushesStillWait() {
        var pushStarted = new CountDownLatch(1);
        var pushMayGo = new CountDownLatch(1);
        var mailSent = new CountDownLatch(1);
        queue(handler("PUSH", 1, payload -> {
            pushStarted.countDown();
            await(pushMayGo);
        }), handler("MAIL", 1, payload -> mailSent.countDown()));

        for (int i = 0; i < 200; i++) {
            queue.add("PUSH", "p" + i);
        }
        await(pushStarted);
        queue.add("MAIL", "reset");
        await(mailSent);
        assertThat(waiting.values()).filteredOn(job -> job.getKind().equals("PUSH")).as("the pushes still wait").hasSize(200);
        pushMayGo.countDown();
    }

    @Test
    void severalAreOnTheWayAtOnceUpToTheLimitAndEachGoesOnce() {
        int count = 120;
        var now = new AtomicInteger();
        var most = new AtomicInteger();
        var sent = new ConcurrentSkipListMap<String, Integer>();
        var firstFour = new CountDownLatch(4);
        var all = new CountDownLatch(count);
        queue(handler("PUSH", 4, payload -> {
            most.accumulateAndGet(now.incrementAndGet(), Math::max);
            firstFour.countDown();
            await(firstFour);
            sent.merge(payload, 1, Integer::sum);
            now.decrementAndGet();
            all.countDown();
        }));

        // All are waiting before the lane looks: a first look that found fewer than four would wait here for the rest.
        for (int i = 0; i < count; i++) {
            jobs.save(new OutboxJob("PUSH", "p" + i));
        }
        queue.work();
        await(all);
        assertThat(most).hasValue(4);
        assertThat(sent).hasSize(count).allSatisfy((payload, times) -> assertThat(times).as(payload).isEqualTo(1));
    }

    @Test
    void whatIsStillWaitingIsSentOnTheNextRun() {
        var mailSent = new CountDownLatch(1);
        queue(handler("MAIL", 1, payload -> mailSent.countDown()));
        jobs.save(new OutboxJob("MAIL", "left before a restart"));
        queue.work();
        await(mailSent);
        assertThat(List.copyOf(claimed.keySet())).hasSize(1);
    }
}
