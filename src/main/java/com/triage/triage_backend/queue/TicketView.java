package com.triage.triage_backend.queue;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Số thứ tự của một lượt khám tại một khoa. ticketCode dạng NOI-007 để in/hiển thị cho bệnh nhân. */
public record TicketView(
        long id,
        long visitId,
        long departmentId,
        String departmentName,
        String ticketCode,
        int ticketNumber,
        LocalDate queueDate,
        String priority,
        String status,
        String roomName,
        LocalDateTime createdAt) { }

