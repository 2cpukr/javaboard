package com.javaboard.domain.poll;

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

/** One option of a {@link Poll} (V20 {@code poll_options}), shown in {@code position} order. */
@Entity
@Table(name = "poll_options", uniqueConstraints =
        @UniqueConstraint(name = "uk_poll_options_position", columnNames = {"poll_id", "position"}))
public class PollOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poll_id", nullable = false, updatable = false)
    private Poll poll;

    @Column(nullable = false)
    private Integer position;

    @Column(nullable = false, length = 100)
    private String label;

    protected PollOption() {
    }

    PollOption(Poll poll, int position, String label) {
        this.poll = poll;
        this.position = position;
        this.label = label;
    }

    public Long getId() { return id; }
    public int getPosition() { return position; }
    public String getLabel() { return label; }
}
