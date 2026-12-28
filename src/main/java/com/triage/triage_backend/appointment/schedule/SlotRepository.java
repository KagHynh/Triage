package com.triage.triage_backend.appointment.schedule;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SlotRepository {

    /** Một khung giờ còn trống kèm thông tin bác sĩ, khoa, phòng để hiển thị khi chọn lịch. */
    public record SlotView(long slotId, long scheduleId, long doctorId, String doctorName, Long departmentId,
    						String departmentName, String roomName, LocalDateTime startAt, LocalDateTime endAt) { }

    private final JdbcTemplate jdbc;

    public SlotRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Khung giờ còn trống = slot AVAILABLE + lịch làm việc OPEN + bác sĩ còn hoạt động + chưa qua giờ.
     * Các điều kiện doctorId, departmentId, date là tùy chọn.
     */
    
    public List<SlotView> findAvailable(Long doctorId, Long departmentId, LocalDate date, LocalDateTime now) {
        StringBuilder sql = new StringBuilder("""
                SELECT ts.id AS slot_id, ds.id AS schedule_id,
                       e.id AS doctor_id, e.full_name AS doctor_name,
                       d.id AS department_id, d.name AS department_name,
                       r.name AS room_name, ts.start_at, ts.end_at
                FROM time_slots ts
                JOIN doctor_schedules ds ON ds.id = ts.schedule_id
                JOIN employees e ON e.id = ds.doctor_id
                LEFT JOIN departments d ON d.id = e.department_id
                JOIN rooms r ON r.id = ds.room_id
                WHERE ts.status = 'AVAILABLE'
                  AND ds.status = 'OPEN'
                  AND e.is_active = TRUE
                  AND e.employee_type = 'DOCTOR'
                  AND ts.start_at > ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(Timestamp.valueOf(now));

        if (doctorId != null) {
            sql.append(" AND e.id = ?");
            args.add(doctorId);
        }
        if (departmentId != null) {
            sql.append(" AND d.id = ?");
            args.add(departmentId);
        }
        if (date != null) {
            sql.append(" AND ts.start_at >= ? AND ts.start_at < ?");
            args.add(Timestamp.valueOf(date.atStartOfDay()));
            args.add(Timestamp.valueOf(date.plusDays(1).atStartOfDay()));
        }
        sql.append(" ORDER BY ts.start_at, e.full_name LIMIT 500");

        return jdbc.query(sql.toString(), (rs, n) -> new SlotView(
                rs.getLong("slot_id"),
                rs.getLong("schedule_id"),
                rs.getLong("doctor_id"),
                rs.getString("doctor_name"),
                rs.getObject("department_id", Long.class),
                rs.getString("department_name"),
                rs.getString("room_name"),
                rs.getTimestamp("start_at").toLocalDateTime(),
                rs.getTimestamp("end_at").toLocalDateTime()), args.toArray());
    }
}
