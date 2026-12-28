package com.triage.triage_backend.checkin;

import java.time.LocalDateTime;

public record VisitView (long id ,long patientId, String patientName, Long appointmentId, 
						 String arrivalType, LocalDateTime checinAt, long checkinBy, long departmentId, String departmentName, String status) {}

