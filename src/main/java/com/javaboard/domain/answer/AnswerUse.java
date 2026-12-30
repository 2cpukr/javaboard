package com.javaboard.domain.answer;

import com.javaboard.domain.member.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/**
 * How many answers of an AI a member asked for on the last day they did (V197 {@code answer_uses}, a row a member), for
 * the day's limits; nothing of what was asked.
 */
@Entity
@Table(name = "answer_uses", uniqueConstraints = @UniqueConstraint(name = "uk_answer_uses", columnNames = "user_id"))
public class AnswerUse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    /** Of the site's time zone. */
    @Column(name = "use_date", nullable = false)
    private LocalDate useDate;

    @Column(nullable = false)
    private int asked;

    protected AnswerUse() {
    }

    public AnswerUse(User user, LocalDate useDate) {
        this.user = user;
        this.useDate = useDate;
    }
}
