	package com.triage.triage_backend.appointment;

import java.util.EnumSet;
import java.util.Set;

/**
 * Trạng thái lịch hẹn (khớp CHECK của bảng appointments) kèm quy tắc chuyển trạng thái.
 *
 * PENDING    -> CONFIRMED, CANCELLED
 * CONFIRMED  -> CHECKED_IN, CANCELLED, NO_SHOW
 * CHECKED_IN -> COMPLETED
 * COMPLETED, CANCELLED, NO_SHOW: trạng thái cuối, không chuyển tiếp được nữa
 */
public enum AppointmentStatus {
    PENDING, CONFIRMED, CHECKED_IN, COMPLETED, CANCELLED, NO_SHOW;

    public Set<AppointmentStatus> allowedNext() {
        return switch (this) {
            case PENDING -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(CHECKED_IN, CANCELLED, NO_SHOW);
            case CHECKED_IN -> EnumSet.of(COMPLETED);
            case COMPLETED, CANCELLED, NO_SHOW -> EnumSet.noneOf(AppointmentStatus.class);
        };
    }

    public boolean canMoveTo(AppointmentStatus target) {
        return allowedNext().contains(target);
    }
}
