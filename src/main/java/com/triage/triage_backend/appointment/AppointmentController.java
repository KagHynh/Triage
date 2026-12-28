package com.triage.triage_backend.appointment;

import com.triage.triage_backend.security.Actor;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 *  Các endpoint đặt lịch. Người thao tác lấy từ JWT
 *@PreAuthorize chặn theo VAI TRÒ
 */
@RestController
@RequestMapping("/api/appointments")

public class AppointmentController {

    private final AppointmentService service;

    public AppointmentController(AppointmentService service) {
        this.service = service;
    }

    /** POST /api/appointments : đặt lịch mới */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','PATIENT')")

    public AppointmentView book(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AppointmentRequests.Book body) {
    	return service.book(Actor.from(jwt), body);
}


    /** GET /api/appointments/{id} : xem một lịch hẹn */
    @GetMapping("/{id}")
    public AppointmentView get(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id) {
        return service.get(Actor.from(jwt), id);
    }

    /** GET /api/appointments?patientId=&doctorId=&date=YYYY-MM-DD&status=PENDING */

    @GetMapping
    public List<AppointmentView> search(
    		 @AuthenticationPrincipal Jwt jwt,
             @RequestParam(name = "patientId", required = false) Long patientId,
             @RequestParam(name = "doctorId", required = false) Long doctorId,
             @RequestParam(name = "date", required = false)
             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
             @RequestParam(name = "status", required = false) AppointmentStatus status)
    {
        return service.search(Actor.from(jwt), patientId, doctorId, date, status);
    }

    /** POST /api/appointments/{id}/confirm : chỉ nhân viên*/
    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST')")
    public AppointmentView confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id) {
        return service.confirm(Actor.from(jwt), id);
    }


    /** POST /api/appointments/{id}/cancel : nhan vien va ben nhan hoac chu lich */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','PATIENT')")
    public AppointmentView cancel(@AuthenticationPrincipal Jwt jwt,@PathVariable("id") long id, @Valid @RequestBody AppointmentRequests.Cancel body)
    {
    	return service.cancel(Actor.from(jwt), id, body.reason());
    }


    /** POST /api/appointments/{id}/reschedule :  nhân viên, hoặc bệnh nhân chủ lịch ) */
    @PostMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','PATIENT')")
    public AppointmentView reschedule(@AuthenticationPrincipal Jwt jwt,@PathVariable("id") long id, @Valid @RequestBody AppointmentRequests.Reschedule body) 
    {
    	return service.reschedule(Actor.from(jwt), id, body);
    }
}

