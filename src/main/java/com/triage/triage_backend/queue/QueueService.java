package com.triage.triage_backend.queue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.triage.triage_backend.audtit.AuditService;
import com.triage.triage_backend.checkin.VisitRepository;
import com.triage.triage_backend.checkin.VisitStatus;
import com.triage.triage_backend.common.exception.ApiException;
import com.triage.triage_backend.queue.QueueRepository.QueueSummary;
import com.triage.triage_backend.queue.QueueRepository.TicketRow;
import com.triage.triage_backend.security.Actor;
import com.triage.triage_backend.security.Role;

@Service
public class QueueService {
		public static final String PRIORITY_NORMAL = "NORMAL";

	    
//vi tri cua stt: khoa co bao nhieu nguoi cho , doi bao nhieu ng den truoc 
	   public record Position (String ticketcode, String status, int ahead, int waiting) {}
	   
		private final QueueRepository repo ;   
		private final VisitRepository visits;
		private final AuditService audit;
	   
	   public  QueueService(QueueRepository repo, VisitRepository visits, AuditService audit) 
	   {
		   this.repo=repo;
		   this.visits=visits;
		   this.audit=audit;
	   }
	   
// Trans cap so thu tu
	    @Transactional
	    public TicketView issueTicket(long visitId, long departmentId, Long roomId, String priority) {
	        LocalDate today = LocalDate.now();
	        int number = repo.nextTicketNumber(departmentId, today);
	        long ticketId = repo.insertTicket(visitId, departmentId, roomId, today, number, priority);
	        return repo.findTicketById(ticketId).orElseThrow();
	    }
	    
	    @Transactional(readOnly = true)
	    public Optional<TicketView> currentTicket(long visitId) {
	        return repo.findLatestTicketByVisit(visitId);
	    }

// Hang doi
	    @Transactional(readOnly = true)
	    public List<QueueItem> board(Actor actor, Long departmentId, LocalDate date) {
	        Long dept = departmentId;
	        if (actor.role() == Role.DOCTOR) {
	            dept = actor.employeeId() == null ? null
	                    : repo.departmentOfEmployee(actor.employeeId()).orElse(null);
	            if (dept == null) return List.of();
	        } else if (!actor.isStaff()) {
	            throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền xem hàng đợi");
	        }
	        return repo.board(dept, date != null ? date : LocalDate.now());
	    }

	    @Transactional(readOnly = true)
	    public List<QueueSummary> summary(LocalDate date) {
	        return repo.summary(date != null ? date : LocalDate.now());
	    }
	   
// so nguoi cho trong 1 khoa 
	    @Transactional(readOnly = true)
	    public int waitingCount(long departmentId) {
	        return repo.waitingCount(departmentId, LocalDate.now());
	    }

// Benh nhan xem vi tri của minh
	    
	    @Transactional(readOnly = true)
	    public Position position(Actor actor, long ticketId) 
	    {
	        TicketView t = repo.findTicketById(ticketId).orElseThrow(
	                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy số thứ tự " + ticketId));

	        if (actor.role() == Role.PATIENT) {
	            Long owner = repo.patientOfVisit(t.visitId()).orElse(null);
	            boolean mine = owner != null && actor.patientId() != null
	                    && actor.patientId().longValue() == owner.longValue();
	            if (!mine) {
	                throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy số thứ tự " + ticketId);
	            }
	        } else {
	            authorize(actor, t.departmentId());
	        }

	        boolean open = "WAITING".equals(t.status()) || "CALLED".equals(t.status());
	        int ahead = open ? repo.aheadCount(ticketId) : 0;
	        return new Position(t.ticketCode(), t.status(), ahead, repo.waitingCount(t.departmentId(), t.queueDate()));
	    }
	    
// Goi so ,Kham, Hoan tat , bo qua
	    @Transactional
	    public TicketView call(Actor actor, long ticketId) {
	        return move(actor, ticketId, "QUEUE_CALL", List.of("WAITING"), "CALLED", null);
	    }

	    @Transactional
	    public TicketView start(Actor actor, long ticketId) {
	        return move(actor, ticketId, "QUEUE_START", List.of("CALLED"), "IN_PROGRESS", VisitStatus.IN_PROGRESS);
	    }

	    @Transactional
	    public TicketView complete(Actor actor, long ticketId) {
	        return move(actor, ticketId, "QUEUE_COMPLETE", List.of("IN_PROGRESS"), "COMPLETED", VisitStatus.COMPLETED);
	    }

	    @Transactional
	    public TicketView skip(Actor actor, long ticketId) {
	        return move(actor, ticketId, "QUEUE_SKIP", List.of("WAITING", "CALLED"), "SKIPPED", null);
	    }

	    private TicketView move(Actor actor, long ticketId, String auditAction, List<String> allowedFrom, String to, VisitStatus visitStatus) 
	    {
	    	 requireActiveUser(actor);
	        TicketRow t = lockAuthorized(actor, ticketId);
	        if (!allowedFrom.contains(t.status())) {
	            throw new ApiException(HttpStatus.CONFLICT,
	                    "Số thứ tự đang ở trạng thái " + t.status() + ", không thể chuyển sang " + to);
	        }
	        repo.updateTicketStatus(ticketId, to);
	        if (visitStatus != null) {
	            visits.updateStatus(t.visitId(), visitStatus);
	        }
	        audit.log(actor.userId(), auditAction, "queue_ticket", ticketId,
	                Map.of("status", t.status()), Map.of("status", to));
	        return repo.findTicketById(ticketId).orElseThrow();
	    }

// Chuyen khoa
/**
* Chuyển bệnh nhân sang khoa khác: số cũ thành TRANSFERRED, khoa mới cấp số MỚI (giữ nguyên mức ưu tiên),
* lượt khám trỏ sang khoa mới và ghi một dòng vào department_transfers kèm lý do. Tất cả trong một transaction.
*/	    
	    @Transactional
	    public TicketView transfer(Actor actor, long ticketId, long toDepartmentId, String reason) {
	        requireActiveUser(actor);
	        TicketRow old = lockAuthorized(actor, ticketId);
	        if (!List.of("WAITING", "CALLED").contains(old.status())) {
	            throw new ApiException(HttpStatus.CONFLICT,
	                    "Chỉ chuyển khoa được khi số thứ tự đang chờ hoặc đã được gọi (hiện tại: " + old.status() + ")");
	        }
	        if (old.departmentId() == toDepartmentId) {
	            throw new ApiException(HttpStatus.BAD_REQUEST, "Khoa đích trùng với khoa hiện tại");
	        }
	        if (!repo.departmentActive(toDepartmentId)) {
	            throw new ApiException(HttpStatus.NOT_FOUND,
	                    "Không tìm thấy khoa " + toDepartmentId + " hoặc khoa không còn hoạt động");
	        }

	        return doTransfer(actor.userId(), old, toDepartmentId, old.priority(), reason.trim());
	    }

// Ghi đè của triage: đưa lượt khám về khoa nhân viên đã chọn với mức ưu tiên mới.
// priority = null nghĩa là giữ nguyên mức hiện tại. Nếu bệnh nhân đã ở đúng khoa thì chỉ cập nhật mức
// ưu tiên (không cấp số mới). Chạy chung transaction của người gọi.	    
	    
	    @Transactional
	    public TicketView assignDepartment(long actorUserId, long visitId, long toDepartmentId,String priority, String reason) {
	        TicketRow old = repo.lockOpenTicketByVisit(visitId).orElseThrow(() -> new ApiException(
	                HttpStatus.CONFLICT, "Lượt khám không còn số thứ tự đang chờ (đã vào khám hoặc đã kết thúc)"));
	        if (!repo.departmentActive(toDepartmentId)) {
	            throw new ApiException(HttpStatus.NOT_FOUND,
	                    "Không tìm thấy khoa " + toDepartmentId + " hoặc khoa không còn hoạt động");
	        }
	        String newPriority = priority != null ? priority : old.priority();
	        if (old.departmentId() == toDepartmentId) {
	            if (!newPriority.equals(old.priority())) {
	                repo.updateTicketPriority(old.id(), newPriority);
	                audit.log(actorUserId, "QUEUE_PRIORITY", "queue_ticket", old.id(),
	                        Map.of("priority", old.priority()), Map.of("priority", newPriority));
	            }
	            return repo.findTicketById(old.id()).orElseThrow();
	        }
	        return doTransfer(actorUserId, old, toDepartmentId, newPriority, reason);
	    }

	    private TicketView doTransfer(long actorUserId, TicketRow old, long toDepartmentId, String priority, String reason) {
	        LocalDate today = LocalDate.now();
	        repo.updateTicketStatus(old.id(), "TRANSFERRED");
	        int number = repo.nextTicketNumber(toDepartmentId, today);
	        long newId = repo.insertTicket(old.visitId(), toDepartmentId, null, today, number, priority);
	        visits.updateDepartment(old.visitId(), toDepartmentId);
	        repo.insertTransfer(old.visitId(), old.departmentId(), toDepartmentId, old.id(), newId,
	                reason, actorUserId);

	        audit.log(actorUserId, "QUEUE_TRANSFER", "visit", old.visitId(),
	                Map.of("departmentId", old.departmentId(), "ticketId", old.id()),
	                Map.of("departmentId", toDepartmentId, "ticketId", newId));
	        return repo.findTicketById(newId).orElseThrow();
	    }
	    
	    
	    // HÀM PHỤ

	    private TicketRow lockAuthorized(Actor actor, long ticketId) {
	        TicketRow t = repo.lockTicket(ticketId).orElseThrow(
	                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy số thứ tự " + ticketId));
	        authorize(actor, t.departmentId());
	        return t;
	    }
	    
	    private void authorize(Actor actor, long departmentId) {
	        if (actor.isStaff()) return;
	        if (actor.role() == Role.DOCTOR && actor.employeeId() != null
	                && repo.departmentOfEmployee(actor.employeeId()).map(d -> d == departmentId).orElse(false)) {
	            return;
	        }
	        throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền thao tác hàng đợi của khoa này");
	    }
	    
	    
/** Token còn hạn nhưng tài khoản đã bị khóa thì không cho ghi dữ liệu. */
	    private void requireActiveUser(Actor actor) {
	        if (!visits.userActive(actor.userId())) {
	            throw new ApiException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại hoặc đã bị khóa");
	        }
	    }	    


}
