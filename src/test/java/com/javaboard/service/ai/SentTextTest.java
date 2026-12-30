package com.javaboard.service.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** What is taken out of members' words before an AI outside gets them, and what a sale post needs to keep. All data is made up. */
class SentTextTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            연락 010-1234-5678 주세요            | 연락 (전화번호) 주세요
            01012345678                          | (전화번호)
            010 1234 5678입니다                  | (전화번호)입니다
            +82 10-1234-5678                     | (전화번호)
            ０１０－１２３４－５６７８           | (전화번호)
            0507-1234-5678                       | (전화번호)
            0212345678                           | (전화번호)
            02) 123-4567                         | (전화번호)
            1588-1234                            | (전화번호)
            연락처는 1234-5678                   | 연락처는 (전화번호)
            공일공 일이삼사 오육칠팔             | (전화번호)
            공일공-1234-오육칠팔로 문자          | (전화번호)로 문자
            공1공.일2삼4.5678                    | (전화번호)
            O1O 1234 5678                        | (전화번호)
            0 1 0 1 2 3 4 5 6 7 8                | (전화번호)
            010/1234/5678                        | (전화번호)
            010~1234~5678                        | (전화번호)
            a.b+c@mail.example.co.kr로           | (이메일)로
            hong(at)example.com                  | (이메일)
            hong골뱅이네이버                     | (이메일)
            hong @ naver.com                     | (이메일)
            카톡 hong1234 주세요                 | 카톡 (메신저 아이디) 주세요
            카톡 아이디: hong1234                | 카톡 아이디: (메신저 아이디)
            https://open.kakao.com/o/sAbCdEf 로  | (메신저 아이디) 로
            900101-1234567                       | (주민등록번호)
            900101 - 1234567                     | (주민등록번호)
            9001011234567                        | (주민등록번호)
            1234-5678-9012-3456                  | (카드번호)
            1234 5678 9012 3456                  | (카드번호)
            4123456789012345                     | (카드번호)
            11-12-345678-90                      | (면허번호)
            여권번호 M12345678                   | 여권번호 (여권번호)
            여권 M123A4567                       | 여권 (여권번호)
            국민은행 123456-78-901234            | 국민은행 (계좌번호)
            카카오뱅크 3333011234567             | 카카오뱅크 (계좌번호)
            3333-01-1234567                      | (계좌번호)
            신한 110-123-456789 예금주 홍길동    | 신한 (계좌번호) 예금주 (이름)
            받는 분: 홍길동                      | 받는 분: (이름)
            서울 강남구 테헤란로 123 가나빌딩 4층 | 서울 강남구 (자세한 주소)
            수원시 영통구 매탄로12번길 34-5, 101동 1203호 | 수원시 영통구 (자세한 주소)
            부산 해운대구 우동 123-4번지         | 부산 해운대구 (자세한 주소)
            우리 집은 101동 1203호               | 우리 집은 (자세한 주소)
            """)
    void personalDataIsTakenOut(String written, String sent) {
        assertThat(SentText.withoutPersonalData(written)).isEqualTo(sent);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "RTX 4090 24GB 1,500,000원", "WD Ultrastar HC550 WUH721818ALE6L4 18TB 4개 일괄 120만원", "E5-2680 v4 두 개, X10DRi-T4+",
            "HP 875545-001 새 제품", "LSI 9361-8i, SAS9300-8i", "가격 350000 택포", "2026-12-30 구입, 2027-01-05까지", "2024-2026년",
            "공인 IP 192.168.1.132, 포트 8080", "해상도 3840x2160", "S/N S3Z8NB0K123456", "NVMe 7200 RPM 256 MB", "DDR4-3200 32GB x 4",
            "서울 강남구 직거래, 강남역 2번 출구", "추가로 50000원 할인", "서울 중구 별도로 10만원", "국민 카드 됩니다", "하나 팔고 2개 남음 5만원",
            "이름 있는 회사 파워 750W", "제품 이름: 그래픽카드", "공유기 공일이", "카톡 주세요", "19:31 올림", "10 11 12 13 14 15세대",
            "우리 회사에서 쓰던 1200W 2대 800W 3대", "UPS 1500VA 2023년 3월 구입", "시스코 WS-C2960X-48TS-L", "@멘션 좋아요"})
    void whatASaleSaysStays(String written) {
        assertThat(SentText.withoutPersonalData(written)).isEqualTo(written);
    }

    @Test
    void aNumberCutInTwoIsNotSentInHalf() {
        var text = "가".repeat(95) + " 010-1234-5678 " + "나".repeat(200);
        assertThat(SentText.opening(text.substring(0, 100 + SentText.MARGIN), 100))
                .startsWith("가".repeat(90)).doesNotContainPattern("\\d").hasSizeLessThanOrEqualTo(100);
        assertThat(SentText.opening(("가".repeat(152) + "010-1234-5678").substring(0, 160), 100)).isEqualTo("가".repeat(100));
        assertThat(SentText.opening("짧은 글", 100)).isEqualTo("짧은 글");
        assertThat(SentText.opening("", 100)).isEmpty();
    }

    /** Every shape is bounded: a post made to be slow is not. */
    @Test
    void aLongTextTakesNoTime() {
        for (var part : new String[]{"0 1 0 ", "1-", "a.", "가로 ", "은행 1 ", "9", "공일공", "여권 "}) {
            var text = part.repeat(3000 / part.length());
            var start = System.nanoTime();
            SentText.withoutPersonalData(text);
            assertThat((System.nanoTime() - start) / 1_000_000).as(part).isLessThan(1000);
        }
    }
}
