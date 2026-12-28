package com.triage.triage_backend.security;

import org.springframework.security.oauth2.jwt.Jwt;


public record Actor(long userId, Role role, Long patientId, Long employeeId) {

    public static Actor from(Jwt jwt) {
        return new Actor(
                Long.parseLong(jwt.getSubject()),
                Role.valueOf(jwt.getClaimAsString("role")),
                asLong(jwt.getClaim("pid")),
                asLong(jwt.getClaim("eid")));
    }

    public boolean isStaff() {
        return role == Role.ADMIN || role == Role.RECEPTIONIST;
    }

    private static Long asLong(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }
}
