package com.triage.triage_backend.audtit;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.triage.triage_backend.audtit.AuditService.AuditView;

@RestController
@RequestMapping("/api/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AuditController {
	private final AuditService service;
	
	public AuditController (AuditService service)
	{
		this.service=service;
	}
	
	// get api
	@GetMapping
	public List<AuditView> list (
			@RequestParam(name = "entityType", required = false) String entityType,
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "limit", defaultValue = "100") int limit)
	{
		return  service.list(entityType, action, limit);
				
	}
}
