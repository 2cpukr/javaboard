package com.javaboard.service.message;

import java.util.List;

/** Messages a site mailing sent were taken back (마케팅 발송 회수), published before they are deleted. */
public record MessagesRecalledEvent(List<Long> messageIds) {
}
