package com.triage.triage_backend.triage;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

// thao tac tren bang red_flag_rule_sets : moi dong la mot phien ban cua bo quy tac
@Repository
public class RuleSetRepository {
	public record RuleSetRow(long id, int version, String status, String content) { }

    public record RuleSetSummary(long id, int version, String status, Long createdBy, Long approvedBy,LocalDateTime approvedAt, LocalDateTime createdAt) { }

    private final JdbcTemplate jdbc;
    public RuleSetRepository(JdbcTemplate jdbc) 
    {
    	this.jdbc=jdbc;
		
	}
 //Bo quy tat dang ap dung cho (active) moi nhat
    public Optional<RuleSetRow> active() {
        return jdbc.query("""
                SELECT id, version, status, content::text AS content
                FROM red_flag_rule_sets WHERE status = 'ACTIVE' ORDER BY version DESC LIMIT 1
                """, (rs, n) -> row(rs)).stream().findFirst();
    }

    public Optional<RuleSetRow> findByVersion(int version) {
        return jdbc.query("""
                SELECT id, version, status, content::text AS content
                FROM red_flag_rule_sets WHERE version = ?
                """, (rs, n) -> row(rs), version).stream().findFirst();
    }

    public List<RuleSetSummary> list() {
        return jdbc.query("""
                SELECT id, version, status, created_by, approved_by, approved_at, created_at
                FROM red_flag_rule_sets ORDER BY version DESC
                """, (rs, n) -> {
                    Timestamp approved = rs.getTimestamp("approved_at");
                    return new RuleSetSummary(
                            rs.getLong("id"),
                            rs.getInt("version"),
                            rs.getString("status"),
                            rs.getObject("created_by", Long.class),
                            rs.getObject("approved_by", Long.class),
                            approved == null ? null : approved.toLocalDateTime(),
                            rs.getTimestamp("created_at").toLocalDateTime());
                });
    }
    
    public int nextVersion() {
        Integer v = jdbc.queryForObject("SELECT COALESCE(MAX(version), 0) + 1 FROM red_flag_rule_sets", Integer.class);
        return Objects.requireNonNull(v);
    }
    
    // Bo quy tac moi : trang thai draft, chi co hieu luc khi duoc kich hoat
    public long insertDraft(int version, String contentJson, long createdBy)
    {
    	 Long id = jdbc.queryForObject("""
                 INSERT INTO red_flag_rule_sets (version, content, status, created_by)
                 VALUES (?, CAST(? AS jsonb), 'DRAFT', ?) RETURNING id
                 """, Long.class, version, contentJson, createdBy);
         return Objects.requireNonNull(id);
    }
    
    public void retireActive() {
        jdbc.update("UPDATE red_flag_rule_sets SET status = 'RETIRED' WHERE status = 'ACTIVE'");
    }
    
    public void activate(int version, long approvedBy) {
        jdbc.update("""
                UPDATE red_flag_rule_sets SET status = 'ACTIVE', approved_by = ?, approved_at = now()
                WHERE version = ?
                """, approvedBy, version);
    }
    private static RuleSetRow row(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new RuleSetRow(rs.getLong("id"), rs.getInt("version"), rs.getString("status"), rs.getString("content"));
    }
    
    
}
