package com.javaboard.service.system;

/**
 * A bean that keeps work in memory and writes it later (counts, logs). Implement it to have the queue on the system
 * status screen; {@link QueueActivity} keeps the numbers.
 */
public interface MemoryQueue {

    QueueStatus queueStatus();
}
