package com.triage.triage_backend.appointment;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;


@Repository
public class AppointmentRepository {

    /** Một khung giờ đã bị KHÓA dòng (FOR UPDATE) kèm thông tin lịch làm việc và bác sĩ. */
    public record SlotLock(long slotId, String slotStatus, LocalDateTime startAt, LocalDateTime endAt,
                           long scheduleId, String scheduleStatus, long doctorId, boolean doctorActive) { }

    /** Dòng lịch hẹn tối thiểu để kiểm tra trạng thái và biết slot/bệnh nhân. */
    public record AppointmentRow(long id, long patientId, long doctorId, long slotId,
                                 String status, String reason) { }

    /** Thông tin cần để check-in: bệnh nhân, bác sĩ, khoa của bác sĩ, phòng khám và giờ hẹn. */
    public record CheckinInfo(long patientId, long doctorId, Long departmentId, Long roomId,
                              LocalDateTime startAt) { }

    private static final String VIEW_SQL = """
            SELECT a.id, a.patient_id, p.full_name AS patient_name,
                   a.doctor_id, e.full_name AS doctor_name,
                   d.id AS department_id, d.name AS department_name,
                   r.name AS room_name,
                   a.slot_id, ts.start_at, ts.end_at,
                   a.reason, a.status, a.rescheduled_from_id, a.cancel_reason,
                   a.created_by, a.created_at
            FROM appointments a
            JOIN patients p ON p.id = a.patient_id
            JOIN employees e ON e.id = a.doctor_id
            LEFT JOIN departments d ON d.id = e.department_id
            JOIN time_slots ts ON ts.id = a.slot_id
            JOIN doctor_schedules ds ON ds.id = ts.schedule_id
            JOIN rooms r ON r.id = ds.room_id
            """;

    private static final RowMapper<AppointmentView> VIEW_MAPPER = (rs, n) -> new AppointmentView(
            rs.getLong("id"),
            rs.getLong("patient_id"),
            rs.getString("patient_name"),
            rs.getLong("doctor_id"),
            rs.getString("doctor_name"),
            rs.getObject("department_id", Long.class),
            rs.getString("department_name"),
            rs.getString("room_name"),
            rs.getLong("slot_id"),
            rs.getTimestamp("start_at").toLocalDateTime(),
            rs.getTimestamp("end_at").toLocalDateTime(),
            rs.getString("reason"),
            rs.getString("status"),
            rs.getObject("rescheduled_from_id", Long.class),
            rs.getString("cancel_reason"),
            rs.getLong("created_by"),
            rs.getTimestamp("created_at").toLocalDateTime());

    private final JdbcTemplate jdbc;

    public AppointmentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- kiểm tra tồn tại

    public boolean patientExists(long patientId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM patients WHERE id = ?", Integer.class, patientId);
        return n != null && n > 0;
    }

    public boolean userActive(long userId) {
        Integer n = jdbc.queryForObject(
                "SELECT count(*) FROM users WHERE id = ? AND is_active = TRUE", Integer.class, userId);
        return n != null && n > 0;
    }

    // khóa dòng (chống đặt trùng)

    /**
     * Đọc khung giờ và KHÓA dòng đó đến hết transaction (FOR UPDATE OF ts).
     * Người thứ hai đặt cùng khung giờ sẽ phải chờ đến khi transaction này kết thúc,
     * rồi đọc lại và thấy trạng thái BOOKED.
     */
    public Optional<SlotLock> lockSlot(long slotId) {
        String sql = """
                SELECT ts.id, ts.status, ts.start_at, ts.end_at,
                       ds.id AS schedule_id, ds.status AS schedule_status, ds.doctor_id,
                       (e.is_active AND e.employee_type = 'DOCTOR') AS doctor_ok
                FROM time_slots ts
                JOIN doctor_schedules ds ON ds.id = ts.schedule_id
                JOIN employees e ON e.id = ds.doctor_id
                WHERE ts.id = ?
                FOR UPDATE OF ts
                """;
        return jdbc.query(sql, (rs, n) -> new SlotLock(
                        rs.getLong("id"),
                        rs.getString("status"),
                        rs.getTimestamp("start_at").toLocalDateTime(),
                        rs.getTimestamp("end_at").toLocalDateTime(),
                        rs.getLong("schedule_id"),
                        rs.getString("schedule_status"),
                        rs.getLong("doctor_id"),
                        rs.getBoolean("doctor_ok")), slotId)
                .stream().findFirst();
    }

    /** Đọc lịch hẹn và KHÓA dòng để không ai sửa trạng thái cùng lúc. */
    public Optional<AppointmentRow> lockAppointment(long id) {
        String sql = "SELECT id, patient_id, doctor_id, slot_id, status, reason "
                + "FROM appointments WHERE id = ? FOR UPDATE";
        return jdbc.query(sql, (rs, n) -> new AppointmentRow(
                        rs.getLong("id"),
                        rs.getLong("patient_id"),
                        rs.getLong("doctor_id"),
                        rs.getLong("slot_id"),
                        rs.getString("status"),
                        rs.getString("reason")), id)
                .stream().findFirst();
    }

    /**
     * Bệnh nhân có lịch hẹn còn hiệu lực nào TRÙNG khoảng thời gian [start, end) không?
     * Hai khoảng trùng nhau khi: start_cũ < end_mới VÀ end_cũ > start_mới.
     * ignoreAppointmentId dùng khi đổi lịch (bỏ qua chính lịch đang được đổi); truyền -1 nếu không cần.
     */
    public boolean patientHasOverlap(long patientId, LocalDateTime start, LocalDateTime end, long ignoreAppointmentId) {
        String sql = """
                SELECT count(*)
                FROM appointments a
                JOIN time_slots ts ON ts.id = a.slot_id
                WHERE a.patient_id = ?
                  AND a.status IN ('PENDING','CONFIRMED','CHECKED_IN')
                  AND ts.start_at < ? AND ts.end_at > ?
                  AND a.id <> ?
                """;
        Integer n = jdbc.queryForObject(sql, Integer.class,
                patientId, Timestamp.valueOf(end), Timestamp.valueOf(start), ignoreAppointmentId);
        return n != null && n > 0;
    }

    // ---------------------------------------------------------------- ghi dữ liệu

    public long insertAppointment(long patientId, long doctorId, long slotId, String reason,
                                  AppointmentStatus status, Long rescheduledFromId, long createdBy) {
        Long id = jdbc.queryForObject(
                "INSERT INTO appointments (patient_id, doctor_id, slot_id, reason, status, "
                        + "rescheduled_from_id, created_by) VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                patientId, doctorId, slotId, reason, status.name(), rescheduledFromId, createdBy);
        return Objects.requireNonNull(id);
    }

    public void updateStatus(long appointmentId, AppointmentStatus status) {
        jdbc.update("UPDATE appointments SET status = ?, updated_at = now() WHERE id = ?",
                status.name(), appointmentId);
    }

    public void markCancelled(long appointmentId, String reason) {
        jdbc.update("UPDATE appointments SET status = 'CANCELLED', cancel_reason = ?, "
                + "updated_at = now() WHERE id = ?", reason, appointmentId);
    }

    public void updateSlotStatus(long slotId, String slotStatus) {
        jdbc.update("UPDATE time_slots SET status = ? WHERE id = ?", slotStatus, slotId);
    }

    /** Ghi một dòng lịch sử mỗi lần trạng thái thay đổi (from = null khi vừa tạo). */
    public void insertHistory(long appointmentId, AppointmentStatus from, AppointmentStatus to,
                              String note, long changedBy) {
        jdbc.update("INSERT INTO appointment_status_history "
                        + "(appointment_id, from_status, to_status, note, changed_by) VALUES (?, ?, ?, ?, ?)",
                appointmentId, from == null ? null : from.name(), to.name(), note, changedBy);
    }

    // ---------------------------------------------------------------- đọc dữ liệu

    /** Khoa lấy từ bác sĩ (employees.department_id), phòng lấy từ lịch làm việc của khung giờ đã đặt. */
    public Optional<CheckinInfo> findCheckinInfo(long appointmentId) {
        String sql = """
                SELECT a.patient_id, a.doctor_id, e.department_id, ds.room_id, ts.start_at
                FROM appointments a
                JOIN employees e ON e.id = a.doctor_id
                JOIN time_slots ts ON ts.id = a.slot_id
                JOIN doctor_schedules ds ON ds.id = ts.schedule_id
                WHERE a.id = ?
                """;
        return jdbc.query(sql, (rs, n) -> new CheckinInfo(
                        rs.getLong("patient_id"),
                        rs.getLong("doctor_id"),
                        rs.getObject("department_id", Long.class),
                        rs.getObject("room_id", Long.class),
                        rs.getTimestamp("start_at").toLocalDateTime()), appointmentId)
                .stream().findFirst();
    }

    public Optional<AppointmentView> findViewById(long id) {
        return jdbc.query(VIEW_SQL + " WHERE a.id = ?", VIEW_MAPPER, id).stream().findFirst();
    }

    /** Tìm theo các điều kiện tùy chọn; điều kiện nào null thì bỏ qua. Tối đa 200 dòng. */
    public List<AppointmentView> search(Long patientId, Long doctorId, LocalDate date,
                                        AppointmentStatus status) {
        StringBuilder sql = new StringBuilder(VIEW_SQL).append(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (patientId != null) {
            sql.append(" AND a.patient_id = ?");
            args.add(patientId);
        }
        if (doctorId != null) {
            sql.append(" AND a.doctor_id = ?");
            args.add(doctorId);
        }
        if (date != null) {
            sql.append(" AND ts.start_at >= ? AND ts.start_at < ?");
            args.add(Timestamp.valueOf(date.atStartOfDay()));
            args.add(Timestamp.valueOf(date.plusDays(1).atStartOfDay()));
        }
        if (status != null) {
            sql.append(" AND a.status = ?");
            args.add(status.name());
        }
        sql.append(" ORDER BY ts.start_at DESC, a.id DESC LIMIT 200");
        return jdbc.query(sql.toString(), VIEW_MAPPER, args.toArray());
    }
}
