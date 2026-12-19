package com.javaboard.service.report;

import com.javaboard.service.point.PointSettings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * The report policy page ({@value #PATH}, open to everyone, linked from the report form): what reporting is for, false
 * reports and the rules against abuse, made from the current {@link ReportRules} and reasons (a rule set to 0 is left
 * out). It never says when a refused member may report again.
 */
@Service
public class ReportPolicyPage {

    public static final String PATH = "/report-policy";
    public static final String TITLE = "신고 정책";

    /** One part of the page. */
    public record Section(String id, String title, List<String> lines) {
    }

    private final ReportRules rules;
    private final ReportReasons reasons;
    private final PointSettings pointSettings;

    public ReportPolicyPage(ReportRules rules, ReportReasons reasons, PointSettings pointSettings) {
        this.rules = rules;
        this.reasons = reasons;
        this.pointSettings = pointSettings;
    }

    @Transactional(readOnly = true)
    public List<Section> sections() {
        var basics = new ArrayList<String>();
        basics.add(rules.messages()
                ? "게시판 규칙에 어긋나는 글·댓글과 받은 쪽지를 관리자에게 알리는 기능입니다. 신고한 회원은 상대에게 알려지지 않습니다."
                : "게시판 규칙에 어긋나는 글·댓글을 관리자에게 알리는 기능입니다. 신고한 회원은 상대에게 알려지지 않습니다.");
        basics.add("신고 항목: " + String.join(", ", reasons.list()) + ", " + ReportReasons.OTHER + "(사유를 직접 적음).");
        basics.add("같은 글·댓글·쪽지는 한 번만 신고할 수 있고, 관리자가 확인한 뒤 처리합니다.");

        var falseReports = new ArrayList<String>();
        falseReports.add("신고 항목에 해당하지 않는 글, 혹은 객관적으로 인정되지 않는 사유로 신고하면 허위신고로 처리되고 신고한 회원에게 경고가 기록됩니다.");
        falseReports.add("특히 '" + ReportReasons.OTHER + "' 신고에서 객관적이지 않은 사유는 인정되지 않으며, 신고 권한이 제한될 수 있습니다.");
        if (rules.falseLimit() > 0) {
            falseReports.add("최근 " + rules.falseDays() + "일 동안 허위신고가 " + rules.falseLimit()
                    + "회 이상이면 신고 기능이 제한됩니다. 기간이 지나 횟수가 줄면 다시 신고할 수 있습니다.");
        }
        falseReports.add("경고는 " + rules.falseDays() + "일 뒤 만료되며, 글쓰기·댓글 등 다른 활동은 제한하지 않습니다.");

        var abuse = new ArrayList<String>();
        if (rules.memberDays() > 0) {
            abuse.add("가입하고 " + rules.memberDays() + "일이 지나야 신고할 수 있습니다.");
        }
        if (rules.minPoints() > 0 && pointSettings.enabled()) {
            abuse.add("포인트가 " + rules.minPoints() + "점 이상 있어야 신고할 수 있습니다.");
        }
        if (rules.dailyLimit() > 0) {
            abuse.add("신고는 하루 " + rules.dailyLimit() + "회까지 할 수 있습니다.");
        }
        if (rules.sameMemberDays() > 0) {
            abuse.add("같은 회원은 " + rules.sameMemberDays() + "일 동안 한 번만 신고할 수 있습니다.");
        }
        if (rules.reportedDays() > 0) {
            abuse.add("다른 회원에게 신고를 받으면 " + rules.reportedDays() + "일 동안 다른 회원을 신고할 수 없습니다.");
        }
        abuse.add("신고가 제한된 동안에는 언제 다시 신고할 수 있는지 따로 알려 드리지 않습니다.");
        return List.of(new Section("basics", "신고", basics), new Section("false", "허위신고", falseReports),
                new Section("abuse", "신고 남용 방지", abuse));
    }
}
