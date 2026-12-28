package com.triage.triage_backend.auth;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

	/** Tài khoản dùng để đăng nhập */
	public record UserAccount(long id, String email, String passHash, String role, boolean active) {
	}

	/** Hồ sơ gắn với tài khoản */
	public record Profile(Long employeeId, Long departmentId, Long patientId, String fullName) {
	}

	public record UserSummary(long id, String email, String role, boolean active, LocalDateTime lastLoginAt) {
	}

	private final JdbcTemplate jdbc;

	public UserRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<UserAccount> findByEmail(String email) {
		return jdbc.query("SELECT id, email, pass_hash, role, is_active FROM users WHERE lower(email) = lower(?)",
				(rs, n) -> new UserAccount(rs.getLong("id"), rs.getString("email"), rs.getString("pass_hash"),
						rs.getString("role"), rs.getBoolean("is_active")),
				email).stream().findFirst();
	}

	public Optional<UserAccount> findById(long id) {
		return jdbc.query("SELECT id, email, pass_hash, role, is_active FROM users WHERE id = ?",
				(rs, n) -> new UserAccount(rs.getLong("id"), rs.getString("email"), rs.getString("pass_hash"),
						rs.getString("role"), rs.getBoolean("is_active")),
				id).stream().findFirst();
	}

	public Profile findProfile(long userId) {
		String sql = """
				SELECT e.id AS employee_id, e.department_id, p.id AS patient_id,
				       COALESCE(e.full_name, p.full_name) AS full_name
				FROM users u
				LEFT JOIN employees e ON e.user_id = u.id
				LEFT JOIN patients  p ON p.user_id = u.id
				WHERE u.id = ?
				""";
		return jdbc
				.query(sql,
						(rs, n) -> new Profile(rs.getObject("employee_id", Long.class),
								rs.getObject("department_id", Long.class), rs.getObject("patient_id", Long.class),
								rs.getString("full_name")),
						userId)
				.stream().findFirst().orElse(new Profile(null, null, null, null));
	}

	public void touchLastLogin(long userId) {
		jdbc.update("UPDATE users SET last_login_at = now() WHERE id = ?", userId);
	}

	public void updatePassword(long userId, String newHash) {
		jdbc.update("UPDATE users SET pass_hash = ?, update_at = now() WHERE id = ?", newHash, userId);
	}

	public List<UserSummary> listAll() {
		return jdbc.query("SELECT id, email, role, is_active, last_login_at FROM users ORDER BY id", (rs, n) -> {
			Timestamp last = rs.getTimestamp("last_login_at");
			return new UserSummary(rs.getLong("id"), rs.getString("email"), rs.getString("role"),
					rs.getBoolean("is_active"), last == null ? null : last.toLocalDateTime());
		});
	}
}
