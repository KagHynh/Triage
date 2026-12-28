package com.triage.triage_backend.queue;

import java.time.LocalDateTime;

public record QueueItem(
        long ticketId,
        long visitId,
        String ticketCode,
        int ticketNumber,
        String priority,
        String status,
        long patientId,
        String patientName,
        long departmentId,
        String departmentName,
        LocalDateTime createdAt,
        LocalDateTime calledAt) { }
