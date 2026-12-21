package com.javaboard.repository.attendance;

import java.time.Instant;
import java.time.LocalDate;

/** One attendance greeting (덕담) with its writer's nickname and day, for the administrator's word search. */
public record GreetingText(Long id, String greeting, String nickname, LocalDate checkDate, Instant createdAt) {
}
