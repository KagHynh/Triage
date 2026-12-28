package com.triage.triage_backend.appointment.schedule;

import com.triage.triage_backend.appointment.schedule.SlotRepository.SlotView;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/slots")
public class SlotController {

    private final SlotRepository repo;

    public SlotController(SlotRepository repo) {
        this.repo = repo;
    }

    /** GET /api/slots/available?doctorId=&departmentId=&date=YYYY-MM-DD */
    @GetMapping("/available")
    public List<SlotView> available(
            @RequestParam(name = "doctorId", required = false) Long doctorId,
            @RequestParam(name = "departmentId", required = false) Long departmentId,
            @RequestParam(name = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return repo.findAvailable(doctorId, departmentId, date, LocalDateTime.now());
    }
}
