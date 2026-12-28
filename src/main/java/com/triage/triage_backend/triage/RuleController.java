package com.triage.triage_backend.triage;

import java.math.BigDecimal;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.triage.triage_backend.triage.RuleService.ActiveRules;
import com.triage.triage_backend.triage.RuleService.RuleResult;
import com.triage.triage_backend.triage.TriageModel.Facts;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/ai/rules")
public class RuleController {
	 public record EvaluateRequest(
	            @Size(max = 2000, message = "Văn bản tối đa 2000 ký tự") String text,
	            @Min(value = 0, message = "Tuổi từ 0 đến 130") @Max(value = 130, message = "Tuổi từ 0 đến 130") Integer ageYears,
	            @DecimalMin(value = "30.0", message = "Nhiệt độ từ 30 đến 45")
	            @DecimalMax(value = "45.0", message = "Nhiệt độ từ 30 đến 45") BigDecimal temperatureC,
	            @Min(20) @Max(300) Integer heartRate,
	            @Min(40) @Max(300) Integer systolicBp,
	            @Min(20) @Max(200) Integer diastolicBp,
	            @Min(4) @Max(80) Integer respRate,
	            @Min(0) @Max(100) Integer spo2,
	            @Min(0) @Max(10) Integer painScore,
	            @DecimalMin("0") @DecimalMax("8760") BigDecimal durationHours) { }

	    private final RuleService service;

	    public RuleController(RuleService service) {
	        this.service = service;
	    }
	  //  POST /api/ai/rules/evaluate : vd {"text":"đau ngực","spo2":95,"ageYears":50} 
	    @PostMapping("/evaluate")
	    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR')")
	    public RuleResult evaluate(@Valid @RequestBody EvaluateRequest r) {
	        Facts facts = new Facts(r.text(), r.ageYears(),
	                r.temperatureC() == null ? null : r.temperatureC().doubleValue(),
	                r.heartRate(), r.systolicBp(), r.diastolicBp(), r.respRate(), r.spo2(), r.painScore(),
	                r.durationHours() == null ? null : r.durationHours().doubleValue());
	        return service.evaluate(facts);
	    }
	    /** GET /api/ai/rules/active : bộ quy tắc đang áp dụng (chỉ đọc) */
	    @GetMapping("/active")
	    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR')")
	    public ActiveRules active() {
	        return service.active();
	    }
}
