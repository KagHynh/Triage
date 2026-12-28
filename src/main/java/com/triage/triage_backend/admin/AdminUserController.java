package com.triage.triage_backend.admin;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import com.triage.triage_backend.auth.UserRepository;
import com.triage.triage_backend.auth.UserRepository.UserSummary;


@RestController
@RequestMapping("api/admin/users")
@PreAuthorize("hasRole('ADMIN')")

public class AdminUserController {

	private final UserRepository users ; 
	public AdminUserController (UserRepository users) {
		this.users=users;
	}
	
	@GetMapping
	public List<UserSummary> list() {
        return users.listAll();
    }
}
