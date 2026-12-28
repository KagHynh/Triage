package com.triage.triage_backend.triage;

import java.util.List;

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

import org.springframework.http.HttpStatus;

import com.fasterxml.jackson.databind.JsonNode;
import com.triage.triage_backend.security.Actor;
import com.triage.triage_backend.triage.RuleSetRepository.RuleSetSummary;

// Phien ban rieng cua admin . agent ko the goi api nay 

@RestController
@RequestMapping("/api/admin/rules")
@PreAuthorize("hasRole('ADMIN')")
public class RuleSetAdminController {
	private final RuleService service;
	
	public RuleSetAdminController(RuleService service)
	{
		this.service=service;
	}
	
	// GET /api/admin/rules : 
	
	@GetMapping
	public List<RuleSetSummary>list()
	{
		return service.list();
	}
	
	/** POST /api/admin/rules : tạo bản NHÁP từ JSON {"rules":[...]} (được kiểm tra cú pháp) */
	@PostMapping 
	@ResponseStatus(HttpStatus.CREATED)
	public RuleSetSummary create(@AuthenticationPrincipal Jwt jwt,@RequestBody JsonNode body )
	{
		return service.createDraft(Actor.from(jwt), body);
	}
	
	/** POST /api/admin/rules/{version}/activate : phê duyệt và áp dụng (bản ACTIVE cũ chuyển RETIRED) */
    @PostMapping("/{version}/activate")
    public RuleSetSummary activate(@AuthenticationPrincipal Jwt jwt, @PathVariable("version") int version) {
        return service.activate(Actor.from(jwt), version);
    }
}
