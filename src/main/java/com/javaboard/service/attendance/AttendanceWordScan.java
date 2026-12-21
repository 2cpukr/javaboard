package com.javaboard.service.attendance;

import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.repository.attendance.GreetingText;
import com.javaboard.service.wordfilter.WordScanItem;
import com.javaboard.service.wordfilter.WordScanPages;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/**
 * Attendance greetings (덕담) not deleted, for the administrator's word search. A hit is named by its writer's nickname
 * and links to that day's attendance page.
 */
@Component
public class AttendanceWordScan implements WordScanSource {

    private final AttendanceCheckRepository checks;

    public AttendanceWordScan(AttendanceCheckRepository checks) {
        this.checks = checks;
    }

    @Override
    public String kind() {
        return "greeting";
    }

    @Override
    public String label() {
        return "덕담";
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    public int scan(Predicate<WordScanItem> visitor) {
        return WordScanPages.scan((before, size) -> checks.findGreetingsBefore(before, Limit.of(size)), GreetingText::id,
                row -> new WordScanItem(row.greeting(), row.nickname(), "출석부",
                        "/attendance?date=" + row.checkDate(), row.createdAt()), visitor);
    }
}
