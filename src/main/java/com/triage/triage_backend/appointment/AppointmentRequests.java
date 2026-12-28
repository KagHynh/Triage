package com.triage.triage_backend.appointment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Các body JSON client gửi lên. Annotation ở đây được kiểm tra khi controller dùng @Valid. */
public final class AppointmentRequests {
    private AppointmentRequests() { }

    /** Đặt lịch: chỉ cần bệnh nhân + khung giờ. Bác sĩ được suy ra từ khung giờ. */
    public record Book(
            @NotNull(message = "patientId là bắt buộc") Long patientId,
            @NotNull(message = "slotId là bắt buộc") Long slotId,
            @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) { }

    public record Cancel(
            @NotBlank(message = "Phải nhập lý do hủy")
            @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) { }

    public record Reschedule(
            @NotNull(message = "newSlotId là bắt buộc") Long newSlotId,
            @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) { }
}
