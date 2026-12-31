# 스킨 설정 (Skin settings)

- `boards.skin_options`, `service/board/skin/SkinOption`, `SkinOptionValues`, `SkinOptionsService`. 게시판마다 값(수수료, 한도)이 필요한 스킨은 게시판 칸을 더하지 않고 `BoardSkin.options()`에 `SkinOption.number(name, label, min, max, default)`로 선언합니다.
- `name=value` 줄로 저장하고, 없거나 모르거나 범위를 벗어난 값은 기본값으로 읽습니다(`BoardSkin.optionValues(board)`). 지금 있는 것: 중고장터의 끝낼 때 돌려줄 포인트·끌어 올리기 포인트·끌어 올리기 간격·끌어 올릴 수 있는 회원그룹 등.
- 회원그룹을 고르는 설정은 `SkinOption.group(name, label, 안 골랐을 때의 말, 설명)`: 그룹 id로 저장하고 0은 안 고름. 창에는 목록으로 나오고(`SkinOptionsView.Item.choices`), 없는 그룹은 400. 설정에서 쓰는 그룹은 지울 수 없습니다(409, `MemberGroupDeletedEvent`).
- 설정을 선언한 스킨의 게시판에는 게시판 관리에 "스킨 설정" 버튼이 생깁니다(`BoardSkins.withOptions`, 대화상자 `#skin-options-dialog`, `admin/boards-ui/board-skin-options.js`, `<template>`에서 설정마다 숫자 칸이나 고르는 목록). `GET`/`PUT /api/admin/boards/{id}/skin-options`(`{"values":{name:value}}`, 선언한 설정 모두 범위 안, 모르는 이름은 400, 설정 없는 스킨은 409), 감사 `BOARD_SKIN_OPTIONS_UPDATE`(`skin=`, 값). 이전 스킨의 값은 남지만 읽지 않습니다.
- **규칙:** 스킨의 게시판별 값은 먼저 스킨 설정에 둡니다.
