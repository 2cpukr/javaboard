package com.javaboard.service.searchlimit;

import com.javaboard.service.system.StatusGauge;
import org.springframework.stereotype.Component;

import java.util.List;

/** The system status line for two-letter search: what the check found and whether it is used. */
@Component
public class BigramSearchGauge implements StatusGauge {

    private final BigramSearch bigram;

    public BigramSearchGauge(BigramSearch bigram) {
        this.bigram = bigram;
    }

    @Override
    public List<Reading> readings() {
        var found = bigram.found();
        var enabled = bigram.enabled();
        String value;
        if (enabled && found == BigramSearch.Found.READY) {
            value = found.label() + ", 두 글자 검색 사용 중";
        } else if (enabled) {
            value = found.label() + ", 설정은 켰지만 쓰지 않음 (3글자 이상인 낱말 필요)";
        } else {
            value = found.label() + ", 설정 꺼짐 (3글자 이상인 낱말 필요)";
        }
        return List.of(new Reading("두 글자 검색 (pg_bigm)", value,
                "사이트 설정 " + BigramSearch.KEY + "을 켜고 DB에 pg_bigm과 색인이 있어야 두 글자 낱말만으로도 검색합니다(INSTALL.md 부록 C). "
                        + "확인은 " + BigramSearch.CHECK_MINUTES + "분마다, 설정을 저장하면 바로",
                enabled && found != BigramSearch.Found.READY));
    }
}
