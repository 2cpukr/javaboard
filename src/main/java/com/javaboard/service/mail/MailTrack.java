package com.javaboard.service.mail;

/**
 * A queued mail whose sender wants to hear what became of it ({@link MailDeliveryListener}): the id of the sender's own
 * record and when that record was made (epoch milliseconds; the partition key of a log partitioned by month).
 */
public record MailTrack(long id, long at) {
}
