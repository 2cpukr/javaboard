# 권한 관리 화면 (Permission overview)

- `/admin/acl`(메뉴 `acl`, `AclPageController`, `AclOverviewService`, `admin/acl-overview.html`, `acl-ui/acl-overview.js`), 보기 전용. 종류가 스스로 목록에 올리는(`AclResourceType.entries()`, `label()`) 회원 대상 중 관리자가 그 메뉴를 READ할 수 있는 것을 상위부터(게시판 그룹 다음 그 게시판들) 보여 주고, 권한마다 누가 가졌는지(가장 낮은 레벨 "누구나"·"회원만"·"레벨 n부터", 그룹, 회원 닉네임; MANAGE를 가진 회원은 "맡은 사람" 칸에만 보이고 그 사람뿐인 칸은 "맡은 사람만"; DENY·다른 우선순위는 "예외 n")를 자기 규칙 또는 흐리게 "<상위> 그룹과 같음"으로(맨 위에 없으면 "규칙 없음") 보입니다.
- 주체를 고르면(`subject=LEVEL:n` / `GROUP:code` — 그 그룹의 레벨 2 회원으로 계산, 또는 `member=<닉네임>` — 그 회원이 로그인했을 때처럼, `MemberAclService.subjectsOfMember`; 차단·레벨 1이면 비회원과 같음) 칸마다 허용·거부와 결정한 규칙(`AclDecision.deciding`, "거부: …", "규칙 없음")을 보입니다.
- 행의 "권한" 버튼은 같은 권한 창(`adminAcl.attach`)을 열어 메뉴 확인과 `ACL_UPDATE` 감사가 그대로 적용됩니다.
