package com.triage.triage_backend.intake;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.triage.triage_backend.intake.IntakeDtos.SymptomView;
import com.triage.triage_backend.intake.IntakeDtos.VitalView;

@Repository
public class IntakeRepository {
	
	private final JdbcTemplate jdbc;
	public IntakeRepository (JdbcTemplate jdbc)
	{
		this.jdbc=jdbc;
	}
	
	
	// chiu chung 
	public long insertSymptom(long visitId, String chiefComplaint, String onset, BigDecimal durationHours,
            Integer painScore, String structuredAnswersJson, String source, long createdBy)
	{
		Long id = jdbc.queryForObject("""
                INSERT INTO symptom_reports (visit_id, chief_complaint, onset, duration_hours, pain_score,
                structured_answers, source, created_by)
				VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
				RETURNING id
				""", Long.class, visitId, chiefComplaint, onset, durationHours, painScore,
                structuredAnswersJson, source, createdBy);
		return Objects.requireNonNull(id);
		
	}
	// sinh hieu 
	public long insertVital(long visitId, BigDecimal temperatureC, Integer heartRate, Integer systolicBp,Integer diastolicBp,
            				 Integer respRate, Integer spo2, BigDecimal weightKg, BigDecimal heightCm, long measuredBy)
	{
		Long id = jdbc.queryForObject("""
					INSERT INTO vital_signs(visit_id, temperature_c, heart_rate, systolic_bp, diastolic_bp,
				                             resp_rate, spo2, weight_kg, height_cm, measured_by)
				     VALUES (?,?,?,?,?,?,?,?,?,?)                   
				     RETURNING id """, Long.class, visitId, temperatureC, heartRate, systolicBp, diastolicBp, respRate,
		                spo2, weightKg, heightCm, measuredBy);
		
		return Objects.requireNonNull(id);
	}
	
	// lay lich : xem cai moi nhat truoc
	public List<SymptomView> listsymptoms(long visitId)
	{
		return jdbc.query("""
				SELECT id, visit_id, chief_complaint, onset, duration_hours, pain_score,
                       structured_answers::text AS structured_answers, source, created_by, created_at
                FROM symptom_reports WHERE visit_id = ? ORDER BY id DESC

				""", (rs, n)-> new SymptomView(
		                rs.getLong("id"),
		                rs.getLong("visit_id"),
		                rs.getString("chief_complaint"),
		                rs.getString("onset"),
		                rs.getBigDecimal("duration_hours"),
		                rs.getObject("pain_score", Integer.class),
		                rs.getString("structured_answers"),
		                rs.getString("source"),
		                rs.getLong("created_by"),
		                rs.getTimestamp("created_at").toLocalDateTime()), visitId);

	}
	
	//
	public List<VitalView> listVitals(long visitId) {
        return jdbc.query("""
                SELECT id, visit_id, temperature_c, heart_rate, systolic_bp, diastolic_bp, resp_rate,
                       spo2, weight_kg, height_cm, measured_by, measured_at
                FROM vital_signs WHERE visit_id = ? ORDER BY id DESC
                """, (rs, n) -> new VitalView(
                rs.getLong("id"),
                rs.getLong("visit_id"),
                rs.getBigDecimal("temperature_c"),
                rs.getObject("heart_rate", Integer.class),
                rs.getObject("systolic_bp", Integer.class),
                rs.getObject("diastolic_bp", Integer.class),
                rs.getObject("resp_rate", Integer.class),
                rs.getObject("spo2", Integer.class),
                rs.getBigDecimal("weight_kg"),
                rs.getBigDecimal("height_cm"),
                rs.getLong("measured_by"),
                rs.getTimestamp("measured_at").toLocalDateTime()), visitId);
    }

	
}
