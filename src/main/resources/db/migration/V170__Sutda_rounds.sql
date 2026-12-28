-- 섯다: 패를 받고 가기나 죽기를 아직 고르지 않은 판(회원마다 하나). 고르면 지우고, 이틀 전 것까지는 밤마다 지운다(죽은 것으로 침).
CREATE TABLE sutda_rounds (
    user_id BIGINT NOT NULL,
    play_date DATE NOT NULL,
    round_no INT NOT NULL,
    bet BIGINT NOT NULL,
    cards VARCHAR(20) NOT NULL,
    CONSTRAINT pk_sutda_rounds PRIMARY KEY (user_id),
    CONSTRAINT fk_sutda_rounds_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
