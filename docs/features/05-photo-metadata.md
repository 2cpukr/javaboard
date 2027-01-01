# 사진 정보 지우기 (Photo metadata)

- 사진 정보 지우기(`service/storage/PhotoMetadata`, `AttachmentStore.store`에서 웹·앱 업로드와 웹편집기 사진 모두): 방향(Orientation)만 남깁니다(설계 검토 04 S09, 개인정보 보호 원칙).
  - JPEG는 Exif를 방향 하나만 든 새 `APP1`로 바꾸고(바로 선 사진은 Exif 없음) XMP·IPTC(`APP13`)·MPF 등 다른 `APPn`과 주석(`COM`)을 빼며, JFIF·색 프로필(`ICC_PROFILE`)·Adobe는 남기고 끝(`EOI`) 뒤에 붙은 추가 사진은 버립니다.
  - PNG는 `tEXt`·`zTXt`·`iTXt`를 빼고 `eXIf`를 방향만으로(CRC 다시 계산), WebP는 `XMP `를 빼고 `EXIF`를 방향만으로(크기·VP8X 플래그 고침).
  - 다시 인코딩하지 않습니다.
  - 구조를 따라갈 수 없는 파일은 정보를 확인할 수 없으므로 올리지 않습니다(400, "사진 파일의 구조를 읽을 수 없어…").
  - GIF는 EXIF가 없어 정보는 그대로 두고, 블록을 따라가 끝(`0x3B`) 뒤에 붙은 데이터만 버립니다(그림 뒤에 숨긴 프로그램·코드가 남지 않게, 사용자 결정 2026-12-21; JPEG `EOI`·PNG `IEND` 뒤도 같음).
  - 개발 중이라 이미 올린 사진은 다시 처리하지 않습니다.
