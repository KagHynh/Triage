package com.triage.triage_backend.audtit;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;


// Nghiep vu quan trong : audit_log la table dung ghi lai nhat ky 
// chi ghi lai nhung nghiep vu trong transaction . neu nghiep vu rollback thi nhat ky cung bien mat . KHONG GHI PASS ,TOKEN 

@Service
public class AuditService {
	public record AuditView(long id, Long actorId, String actorEmail, String action, String entityType,Long entityId, String oldValues, String newValues, LocalDateTime createdAt) {}
	public final JdbcTemplate jdbc;
	public final ObjectMapper mapper;
	
	
    public AuditService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }
    public void log(Long actorId, String action, String entityType, Long entityId, Object oldValues, Object newValues) {
		jdbc.update("""
		        INSERT INTO audit_logs (actor_id, action, entity_type, entity_id, old_values, new_values)
		        VALUES (?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb))
		        """, actorId, action, entityType, entityId, toJson(oldValues), toJson(newValues));
}
    public List<AuditView> list(String entityType, String action, int limit) {
	        StringBuilder sql = new StringBuilder("""
	                SELECT a.id, a.actor_id, u.email AS actor_email, a.action, a.entity_type, a.entity_id,
	                       a.old_values::text AS old_values, a.new_values::text AS new_values, a.created_at
	                FROM audit_logs a
	                LEFT JOIN users u ON u.id = a.actor_id
	                WHERE 1 = 1
	                """);
	        List<Object> arr =new ArrayList<>();
	        //
	        if(entityType!=null && !entityType.isBlank())
	        {
	        	sql.append("AND a.entity_type = ?");
	        	arr.add(entityType);
	        }
	        if(action !=null && !action.isBlank())
	        {
	        	sql.append("AND a.action = ?");
	        	arr.add(action.trim());
	        }
	        sql.append("ORDER BY a.id DESC LIMIT ?");
	        arr.add(Math.min(limit, 500));
	        return jdbc.query(sql.toString(), (rs, n) -> new AuditView(
	                rs.getLong("id"),
	                rs.getObject("actor_id", Long.class),
	                rs.getString("actor_email"),
	                rs.getString("action"),
	                rs.getString("entity_type"),
	                rs.getObject("entity_id", Long.class),
	                rs.getString("old_values"),
	                rs.getString("new_values"),
	                rs.getTimestamp("created_at").toLocalDateTime()), arr.toArray());

    }
    
    
    
    private String toJson(Object value) {
        if (value == null) return null;
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return null;
        }
    }


    
}
