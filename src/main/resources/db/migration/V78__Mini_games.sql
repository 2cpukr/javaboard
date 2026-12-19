-- Mini games (docs/FEATURES.md "Mini games"): how many rounds a member played of each game on a day, to keep the
-- daily limit. Only the count is kept (the points move in point_histories); rows of past days are deleted every night
-- (MiniGamePlays.purge), so at most one day of rows stays.
CREATE TABLE minigame_plays (
    user_id BIGINT NOT NULL,
    play_date DATE NOT NULL,
    game VARCHAR(30) NOT NULL,
    plays INT NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_minigame_plays PRIMARY KEY (user_id, play_date, game),
    CONSTRAINT fk_minigame_plays_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_minigame_plays_date ON minigame_plays (play_date);
