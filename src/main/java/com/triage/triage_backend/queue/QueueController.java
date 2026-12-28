package com.triage.triage_backend.queue;

import com.triage.triage_backend.queue.QueueRepository.QueueSummary;
import com.triage.triage_backend.security.Actor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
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

@RestController
@RequestMapping("/api/queues")
@PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR')")
public class QueueController {

    private final QueueService service;

    public QueueController(QueueService service) {
        this.service = service;
    }
    @GetMapping("/")
    public int test()
    {
          return 0;
    }
    //LOI*
    @GetMapping("/summary")
    public List<QueueSummary> summary(
            @RequestParam(name = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.summary(date);
    }

    @GetMapping
    public List<QueueItem> board(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.board(Actor.from(jwt), departmentId, date);
    }

    @PostMapping("/tickets/{ticketId}/call")
    @ResponseStatus(HttpStatus.OK)
    public TicketView call(@AuthenticationPrincipal Jwt jwt, @PathVariable long ticketId) {
        return service.call(Actor.from(jwt), ticketId);
    }

    @PostMapping("/tickets/{ticketId}/start")
    @ResponseStatus(HttpStatus.OK)
    public TicketView start(@AuthenticationPrincipal Jwt jwt, @PathVariable long ticketId) {
        return service.start(Actor.from(jwt), ticketId);
    }

    @PostMapping("/tickets/{ticketId}/complete")
    @ResponseStatus(HttpStatus.OK)
    public TicketView complete(@AuthenticationPrincipal Jwt jwt, @PathVariable long ticketId) {
        return service.complete(Actor.from(jwt), ticketId);
    }

    @PostMapping("/tickets/{ticketId}/skip")
    @ResponseStatus(HttpStatus.OK)
    public TicketView skip(@AuthenticationPrincipal Jwt jwt, @PathVariable long ticketId) {
        return service.skip(Actor.from(jwt), ticketId);
    }

    @PostMapping("/tickets/{ticketId}/transfer")
    @ResponseStatus(HttpStatus.OK)
    public TicketView transfer(@AuthenticationPrincipal Jwt jwt, @PathVariable long ticketId,
                               @Valid @RequestBody TransferRequest body) {
        return service.transfer(Actor.from(jwt), ticketId, body.toDepartmentId(), body.reason());
    }

    public record TransferRequest(@NotNull @Positive Long toDepartmentId, @NotBlank String reason) {
    }
}
