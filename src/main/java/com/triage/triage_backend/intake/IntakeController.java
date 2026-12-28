package com.triage.triage_backend.intake;

import com.triage.triage_backend.intake.IntakeDtos.SymptomRequest;
import com.triage.triage_backend.intake.IntakeDtos.SymptomView;
import com.triage.triage_backend.intake.IntakeDtos.VitalRequest;
import com.triage.triage_backend.intake.IntakeDtos.VitalView;
import com.triage.triage_backend.security.Actor;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** F18: triệu chứng và chỉ số sinh tồn của một lượt khám (visit). */
@RestController
@RequestMapping("/api/visits")
public class IntakeController {

    private final IntakeService service;

    public IntakeController(IntakeService service) {
        this.service = service;
    }

    /** POST /api/visits/{visitId}/symptoms : nhân viên cho mọi lượt khám, bệnh nhân cho lượt của mình */
    @PostMapping("/{visitId}/symptoms")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','PATIENT')")
    public SymptomView addSymptom(@AuthenticationPrincipal Jwt jwt, @PathVariable("visitId") long visitId,
                                  @Valid @RequestBody SymptomRequest body) {
        return service.addSymptom(Actor.from(jwt), visitId, body);
    }

    /** GET /api/visits/{visitId}/symptoms : mới nhất trước */
    @GetMapping("/{visitId}/symptoms")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR','PATIENT')")
    public List<SymptomView> symptoms(@AuthenticationPrincipal Jwt jwt, @PathVariable("visitId") long visitId) {
        return service.symptoms(Actor.from(jwt), visitId);
    }

    /** POST /api/visits/{visitId}/vitals : chỉ nhân viên */
    @PostMapping("/{visitId}/vitals")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST')")
    public VitalView addVitals(@AuthenticationPrincipal Jwt jwt, @PathVariable("visitId") long visitId,
                               @Valid @RequestBody VitalRequest body) {
        return service.addVitals(Actor.from(jwt), visitId, body);
    }

    /** GET /api/visits/{visitId}/vitals : mới nhất trước */
    @GetMapping("/{visitId}/vitals")
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR','PATIENT')")
    public List<VitalView> vitals(@AuthenticationPrincipal Jwt jwt, @PathVariable("visitId") long visitId) {
        return service.Vitals(Actor.from(jwt), visitId);
    }
}
