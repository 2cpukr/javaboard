package com.javaboard.domain.attacklog;

/** What a request that looks like an attack was after, as "공격 시도" names it. A request is of one kind, the first that fits. */
public enum AttackKind {

    COMMAND("명령 실행"),
    SQL("SQL 끼워 넣기"),
    SCRIPT("스크립트 심기"),
    FILE("서버 파일 엿보기"),
    PROBE("취약점 찾기");

    private final String label;

    AttackKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
