package com.triage.triage_backend.checkin;

public final class CheckinRequest {
	 private CheckinRequest () {}
	  
	  public record Create(Long appointmentId, Long patientId, Long departmentId) { }
}
