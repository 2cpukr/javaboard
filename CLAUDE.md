# javaboard — Claude Code

@AGENTS.md

모든 작업 규칙은 위의 `AGENTS.md` 한 곳에 있습니다(Codex 등 다른 도구와 같은 규칙). 규칙을 고칠 때는 `AGENTS.md`를 고치고, 이 파일에는 Claude Code에만 해당하는 것만 둡니다.

## Claude Code에서만
- 작업 기록의 답변 줄은 `--- 답변, <모델 이름> (Claude Code)`로 씁니다(예: `Claude Opus 5.5 (Claude Code)`).
- 개발 서버(`./gradlew bootRun`, `bootRunFakeSns`)는 백그라운드로 띄우고, 확인이 끝나도 사용자가 쓸 수 있게 켜 둡니다. 전체 테스트·브라우저 테스트는 개발 서버를 멈춘 뒤 돌립니다.
