package com.javaboard.service.message;

import java.util.List;

/**
 * Messages are no longer in their receivers' boxes: the receiver removed them, their retention period ended, or a site
 * mailing was taken back (마케팅 발송 회수). Published in the transaction that takes them out, read ones included.
 */
public record MessagesLeftInboxEvent(List<Long> messageIds) {
}
