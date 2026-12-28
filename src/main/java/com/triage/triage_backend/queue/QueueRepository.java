package com.triage.triage_backend.queue;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.hibernate.validator.cfg.context.ReturnValueConstraintMappingContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class QueueRepository {
	
	public record TicketRow(long id, long visitId, long departmentId, Long roomId,String priority, String status) {}
	public record QueueSummary( long departmentId ,String code, String name,int waiting, int called, int inProgress){}
	
	private static final String PRIORITY_RANK="CASE %s.priority WHEN 'URGENT' THEN 0 WHEN 'PRIORITY' THEN 1 ELSE 2 END";
	
	private static final String TICKET_SQL = """
             SELECT t.id, t.visit_id, t.department_id, d.name AS department_name,
                   d.code || '-' || lpad(t.ticket_number::text, 3, '0') AS ticket_code,
                   t.ticket_number, t.queue_date, t.priority, t.status,
                   r.name AS room_name, t.created_at
            FROM queue_tickets t
            JOIN departments d ON d.id = t.department_id
            LEFT JOIN rooms r ON r.id = t.room_id
            """;

    private static final RowMapper<TicketView> TICKET_MAPPER = (rs, n) -> new TicketView(
            rs.getLong("id"),
            rs.getLong("visit_id"),
            rs.getLong("department_id"),
            rs.getString("department_name"),
            rs.getString("ticket_code"),
            rs.getInt("ticket_number"),
            rs.getDate("queue_date").toLocalDate(),
            rs.getString("priority"),
            rs.getString("status"),
            rs.getString("room_name"),
            rs.getTimestamp("created_at").toLocalDateTime());
    		
    private static final RowMapper<QueueItem> ITEM_MAPPER=(rs, n)->{
    	
    	Timestamp called= rs.getTimestamp("called_at");
    	return new QueueItem(
    			rs.getLong("id"),
                rs.getLong("visit_id"),
                rs.getString("ticket_code"),
                rs.getInt("ticket_number"),
                rs.getString("priority"),
                rs.getString("status"),
                rs.getLong("patient_id"),
                rs.getString("patient_name"),
                rs.getLong("department_id"),
                rs.getString("department_name"),
                rs.getTimestamp("created_at").toLocalDateTime(),
                called == null ? null : called.toLocalDateTime());
    };
    
    private final JdbcTemplate jdbc;

    public QueueRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    
    
    
    //CAP SO
    
    /**
     * Lấy số thứ tự kế tiếp của khoa trong ngày bằng MỘT câu lệnh duy nhất (upsert):
     * - chưa có dòng đếm của khoa/ngày này  -> tạo mới với số 1
     * - đã có                                -> cộng thêm 1
     * Dòng đếm bị KHÓA đến hết transaction, nên hai lễ tân check-in cùng lúc vào cùng khoa sẽ được
     * xếp hàng lần lượt và nhận hai số khác nhau (không bao giờ trùng số).
     * Nếu transaction check-in bị rollback thì bộ đếm cũng được hoàn lại, nên không có số bị "nhảy cóc".
     */
    public int nextTicketNumber(long departmentId, LocalDate date) {
        Integer n = jdbc.queryForObject("""
                INSERT INTO queue_counters (department_id, queue_date, last_number)
                VALUES (?, ?, 1)
                ON CONFLICT (department_id, queue_date)
                DO UPDATE SET last_number = queue_counters.last_number + 1
                RETURNING last_number
                """, Integer.class, departmentId, Date.valueOf(date));
        return Objects.requireNonNull(n);
    }

    public long insertTicket(long visitId, long departmentId, Long roomId, LocalDate date, int ticketNumber, String priority) {
        Long id = jdbc.queryForObject("""
                INSERT INTO queue_tickets (visit_id, department_id, room_id, queue_date, ticket_number, priority, status)
                VALUES (?, ?, ?, ?, ?, ?, 'WAITING')
                RETURNING id
                """, Long.class, visitId, departmentId, roomId, Date.valueOf(date), ticketNumber, priority);
        return Objects.requireNonNull(id);
    }

// Doc so thu tu

    public Optional<TicketView> findTicketById(long id) {
        return jdbc.query(TICKET_SQL + " WHERE t.id = ?", TICKET_MAPPER, id).stream().findFirst();
    }
    /** Số thứ tự mới nhất của lượt khám (sau này khi chuyển khoa sẽ có nhiều số, lấy số cuối). */
    public Optional<TicketView> findLatestTicketByVisit(long visitId) {
        return jdbc.query(TICKET_SQL + " WHERE t.visit_id = ? ORDER BY t.id DESC LIMIT 1",TICKET_MAPPER, visitId).stream().findFirst();
    }
    
// xu ly truong hop : 2 ngươi cung doi 1 trajng thai
    public Optional<TicketRow> lockTicket(long id)
    {
    	 return jdbc.query("""
                 SELECT id, visit_id, department_id, room_id, priority, status
                 FROM queue_tickets WHERE id = ? FOR UPDATE
                 """, (rs, n) -> new TicketRow(
                         rs.getLong("id"),
                         rs.getLong("visit_id"),
                         rs.getLong("department_id"),
                         rs.getObject("room_id", Long.class),
                         rs.getString("priority"),
                         rs.getString("status")), id)
                 .stream().findFirst();
    }
    
// Hang Doi 
    // Bang hang doi trong ngay : chi cac so con trong ngay (đang chờ, đã gọi, đang khám)
    // departmentId = null danh cho tat ca cac khoa
    //Sắp xếp: đang khám -> đã gọi -> đang chờ; trong nhóm chờ: URGENT, PRIORITY, NORMAL; cùng mức theo số thứ tự.
    
    public List<QueueItem> board (Long departmentId, LocalDate date)
    {
    	StringBuilder sql = new StringBuilder("""
    			  SELECT t.id, t.visit_id,
                       d.code || '-' || lpad(t.ticket_number::text, 3, '0') AS ticket_code,
                       t.ticket_number, t.priority, t.status,
                       v.patient_id, p.full_name AS patient_name,
                       t.department_id, d.name AS department_name, t.created_at, t.called_at
                FROM queue_tickets t
                JOIN visits v ON v.id = t.visit_id
                JOIN patients p ON p.id = v.patient_id
                JOIN departments d ON d.id = t.department_id
                WHERE t.queue_date = ?
                  AND t.status IN ('WAITING', 'CALLED', 'IN_PROGRESS')
    			""");
    	List<Object>args= new ArrayList<>();
    	args.add(Date.valueOf(date));
    	if(departmentId != null)
    	{
    		sql.append("AND t.department_id = ?");
    		args.add(departmentId);
    	}
    	sql.append("ORDER BY CASE t.status WHEN 'IN_PROGRESS' THEN 0 WHEN 'CALLED' THEN 1 ELSE 2 END,")
    				.append(String.format(PRIORITY_RANK, "t"))
    				.append("d.name, t.ticket_number");
    	return jdbc.query(sql.toString(), ITEM_MAPPER, args.toArray());
    }

//Phuong thuc dem     
/** Số người đang CHỜ (chưa được gọi) của một khoa trong ngày. */
    public int waitingCount(long departmentId, LocalDate date)
    {
    	return count("""
    			SELECT count(*) 
    			FROM queue_tickets
    			WHERE department_id = ? AND queue_date = ? status = 'WAITING'
    			""", departmentId,Date.valueOf(date));
    }
    public int aheadCount(long ticketId) {
        return count("SELECT count(*) FROM queue_tickets me "
                + "JOIN queue_tickets o ON o.department_id = me.department_id AND o.queue_date = me.queue_date "
                + "WHERE me.id = ? AND o.id <> me.id AND o.status IN ('WAITING', 'CALLED') "
                + "AND (" + String.format(PRIORITY_RANK, "o") + ", o.ticket_number) "
                + "< (" + String.format(PRIORITY_RANK, "me") + ", me.ticket_number)", ticketId);
    }
    
/** Tổng quan tất cả khoa đang hoạt động: đang chờ, đã gọi, đang khám (khoa chưa có ai vẫn hiện số 0). */
    
    public List<QueueSummary> summary(LocalDate date) {
        return jdbc.query("""
                SELECT d.id, d.code, d.name,
                       count(*) FILTER (WHERE t.status = 'WAITING')     AS waiting,
                       count(*) FILTER (WHERE t.status = 'CALLED')      AS called,
                       count(*) FILTER (WHERE t.status = 'IN_PROGRESS') AS in_progress
                FROM departments d
                LEFT JOIN queue_tickets t ON t.department_id = d.id AND t.queue_date = ?
                WHERE d.is_active = TRUE
                GROUP BY d.id, d.code, d.name
                ORDER BY d.name
                """, (rs, n) -> new QueueSummary(
                        rs.getLong("id"),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getInt("waiting"),
                        rs.getInt("called"),
                        rs.getInt("in_progress")), Date.valueOf(date));
    }


 // Ghi data - Đổi trạng thái số thứ tự và tự điền mốc thời gian:
  //CALLED -> called_at; COMPLETED, SKIPPED, TRANSFERRED -> completed_at.
    
    public void updateTicketStatus(long ticketId, String status)
    {
        jdbc.update("""
                UPDATE queue_tickets
                SET status = ?,
                    called_at = CASE WHEN ? = 'CALLED' THEN now() ELSE called_at END,
                    completed_at = CASE WHEN ? IN ('COMPLETED', 'SKIPPED', 'TRANSFERRED')
                                        THEN now() ELSE completed_at END
                WHERE id = ?
                """, status, status, status, ticketId);
    }

/** Ghi một dòng nhật ký chuyển khoa (bảng department_transfers). */    
    public void insertTransfer(long visitId, long fromDepartmentId, long toDepartmentId,long fromTicketId, long toTicketId, String reason, long transferredBy) 
    {
		jdbc.update("""
		INSERT INTO department_transfers (visit_id, from_department_id, to_department_id,
		                               from_ticket_id, to_ticket_id, reason, transferred_by)
		VALUES (?, ?, ?, ?, ?, ?, ?)
		""", visitId, fromDepartmentId, toDepartmentId, fromTicketId, toTicketId, reason, transferredBy);
    }
    
/** Số thứ tự đang mở (chờ hoặc đã gọi) mới nhất của một lượt khám, khóa dòng đến hết transaction. */
    public Optional<TicketRow> lockOpenTicketByVisit(long visitId)
    {
        return jdbc.query("""
                SELECT id, visit_id, department_id, room_id, priority, status
                FROM queue_tickets
                WHERE visit_id = ? AND status IN ('WAITING', 'CALLED')
                ORDER BY id DESC LIMIT 1 FOR UPDATE
                """, (rs, n) -> new TicketRow(
                        rs.getLong("id"),
                        rs.getLong("visit_id"),
                        rs.getLong("department_id"),
                        rs.getObject("room_id", Long.class),
                        rs.getString("priority"),
                        rs.getString("status")), visitId)
                .stream().findFirst();
    }

    public void updateTicketPriority(long ticketId, String priority) 
    {
        jdbc.update("UPDATE queue_tickets SET priority = ? WHERE id = ?", priority, ticketId);
    }    

// TRA CỨU PHỤ
    
    public Optional<Long> departmentOfEmployee(long employeeId) {
        return jdbc.query("SELECT department_id FROM employees WHERE id = ?",
                        (rs, n) -> rs.getObject("department_id", Long.class), employeeId)
                .stream().filter(Objects::nonNull).findFirst();
    }

    public Optional<Long> patientOfVisit(long visitId) {
        return jdbc.query("SELECT patient_id FROM visits WHERE id = ?",
                        (rs, n) -> rs.getLong("patient_id"), visitId)
                .stream().findFirst();
    }

    public boolean departmentActive(long departmentId) {
        return count("SELECT count(*) FROM departments WHERE id = ? AND is_active = TRUE", departmentId) > 0;
    }

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }
}
