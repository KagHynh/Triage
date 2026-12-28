package com.triage.triage_backend.appointment;

import java.time.LocalDateTime;

/** Lịch hẹn đầy đủ thông tin hiển thị (đã JOIN tên bệnh nhân, bác sĩ, khoa, phòng, giờ khám). */
public record AppointmentView
(
        long id,
        long patientId,
        String patientName,
        long doctorId,
        String doctorName,
        Long departmentId,
        String departmentName,
        String roomName,
        long slotId,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String reason,
        String status,
        Long rescheduledFromId,
        String cancelReason,
        long createdBy,
        LocalDateTime createdAt)
{ }
