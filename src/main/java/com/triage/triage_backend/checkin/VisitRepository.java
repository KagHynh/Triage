package com.triage.triage_backend.checkin;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class VisitRepository {
	
	 private static final String VIEW_SQL ="""	 		
	 		SELECT v.id, v.patient_id, p.full_name AS patient_name, v.appointment_id, v.arrival_type,
			 										v.checkin_at, v.checkin_by, v.current_department_id AS department_id,
			 										d.name AS department_name, v.status
			 										FROM visits v JOIN patients p ON p.id = v.patient_id
			 												JOIN departments d ON d.id = v.current_department_id
			 									            """;
	 private static final RowMapper<VisitView> MAPPER = (rs, n)-> new VisitView(
		            rs.getLong("id"),
		            rs.getLong("patient_id"),
		            rs.getString("patient_name"),
		            rs.getObject("appointment_id", Long.class),
		            rs.getString("arrival_type"),
		            rs.getTimestamp("checkin_at").toLocalDateTime(),
		            rs.getLong("checkin_by"),
		            rs.getLong("department_id"),
		            rs.getString("department_name"),
		            rs.getString("status")); 		 										
	
	 private final JdbcTemplate jdbc;
	 public VisitRepository(JdbcTemplate jdbc) {
	        this.jdbc = jdbc;
	        }
	 
	 public boolean userActive(long userId) {
	        return count("SELECT count(*) FROM users WHERE id = ? AND is_active = TRUE", userId) > 0;
	    }

	  public boolean patientExists(long patientId) {
	        return count("SELECT count(*) FROM patients WHERE id = ?", patientId) > 0;
	    }

	  public boolean departmentActive(long departmentId) {
	        return count("SELECT count(*) FROM departments WHERE id = ? AND is_active = TRUE", departmentId) > 0;
	    }
	 
	    /** Bệnh nhân đang có lượt khám chưa hoàn tất (đang chờ hoặc đang khám)? */
	  public boolean hasOpenVisit(long patientId) {
	        return count("SELECT count(*) FROM visits WHERE patient_id = ? "
	                + "AND status IN ('WAITING','IN_PROGRESS')", patientId) > 0;
	    }
	  public long insertVisit(long patientId, Long appointmentId, String arrivalType, long checkinBy, long departmentId, VisitStatus status) {
	    	Long id = jdbc.queryForObject("""
				    INSERT INTO visits (patient_id, appointment_id, arrival_type, checkin_by,
				                        current_department_id, status)
				    VALUES (?, ?, ?, ?, ?, ?)
				    RETURNING id
				    """, Long.class, patientId, appointmentId, arrivalType, checkinBy, departmentId, status.name());
	    	return Objects.requireNonNull(id);
}

	  public Optional<VisitView> findViewById(long id) {
		return jdbc.query(VIEW_SQL + " WHERE v.id = ?", MAPPER, id).stream().findFirst();
		}
	 
	  /** Danh sách lượt khám trong một ngày (theo giờ check-in), lọc thêm theo khoa/bệnh nhân/trạng thái. */
	  
	  public List<VisitView> search(LocalDate date, Long departmentId, Long patientId, VisitStatus status) 
	  {
	        StringBuilder sql = new StringBuilder(VIEW_SQL)
	                .append(" WHERE v.checkin_at >= ? AND v.checkin_at < ?");
	        List<Object> args = new ArrayList<>();
	        args.add(Timestamp.valueOf(date.atStartOfDay()));
	        args.add(Timestamp.valueOf(date.plusDays(1).atStartOfDay()));
	        if (departmentId != null) {
	            sql.append(" AND v.current_department_id = ?");
	            args.add(departmentId);
	        }
	        if (patientId != null) {
	            sql.append(" AND v.patient_id = ?");
	            args.add(patientId);
	        }
	        if (status != null) {
	            sql.append(" AND v.status = ?");
	            args.add(status.name());
	        }
	        sql.append(" ORDER BY v.checkin_at DESC LIMIT 500");
	        return jdbc.query(sql.toString(), MAPPER, args.toArray());
	    }
	  	
	  public void updateStatus(long visitId, VisitStatus status)
	  {
	        jdbc.update("UPDATE visits SET status = ?, updated_at = now() WHERE id = ?", status.name(), visitId);
	  }
	  public void updateDepartment(long visitId, long departmentId) 
	  {
	        jdbc.update("UPDATE visits SET current_department_id = ?, updated_at = now() WHERE id = ?",
	                departmentId, visitId);
	    }
	    private int count(String sql, Object... args)
	    {
	        Integer n = jdbc.queryForObject(sql, Integer.class, args);
	        return n == null ? 0 : n;
	    }
	 
	 
}
