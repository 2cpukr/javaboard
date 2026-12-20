package com.javaboard.service.attendance;

import com.javaboard.domain.common.Sha256;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.ServiceTimeZone;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Limits for every attendance game: the point system on, the hours members may attend (service time zone) and one attendance per
 * address a day. The address is never stored: only a hash of the day and the address, which
 * {@link AttendanceIpPurge} clears the next day.
 */
@Component
public class AttendanceLimits {

    public static final String CLOSED = "지금은 출석할 수 있는 시간이 아닙니다.";
    public static final String POINTS_OFF = "포인트 설정이 되지 않아서 출석을 할 수 없습니다. 관리자에게 포인트 설정을 요청하세요";
    public static final String SAME_ADDRESS = "이 IP에서는 오늘 이미 출석했습니다.";

    private final AttendanceRpsSettings settings;
    private final ServiceTimeZone serviceTimeZone;
    private final PointSettings pointSettings;

    public AttendanceLimits(AttendanceRpsSettings settings, ServiceTimeZone serviceTimeZone, PointSettings pointSettings) {
        this.settings = settings;
        this.serviceTimeZone = serviceTimeZone;
        this.pointSettings = pointSettings;
    }

    /** Whether the point system is on: attendance is all about points, so members cannot attend while it is off. */
    public boolean pointsOn() {
        return pointSettings.enabled();
    }

    /** 409 while the point system is off. */
    public void requirePointsOn() {
        if (!pointsOn()) {
            throw new BusinessException(HttpStatus.CONFLICT, POINTS_OFF);
        }
    }

    /** Whether members may attend now (always when no hours are set). */
    public boolean open() {
        var now = Instant.now().atZone(serviceTimeZone.zone()).toLocalTime();
        return settings.hours().map(hours -> hours.contains(now)).orElse(true);
    }

    /** 409 outside the attendance hours. */
    public void requireOpen() {
        if (!open()) {
            throw new BusinessException(HttpStatus.CONFLICT, CLOSED);
        }
    }

    /** The day's hash of the address when one attendance per address is on, otherwise null. */
    public String addressHash(String address, LocalDate day) {
        return settings.ipOnce() && address != null ? Sha256.hex("attendance:" + day + "|" + address) : null;
    }
}
