package com.javaboard.dto.member.level;

import java.time.Instant;

/** The latest change of many members' levels, which can be undone: from and to which level, how many members, when and by whom. */
public record LevelChangeView(long id, int from, int to, int members, Instant at, String by) {
}
