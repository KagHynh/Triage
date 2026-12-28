package com.triage.triage_backend.appointment;

import com.triage.triage_backend.appointment.AppointmentRepository.AppointmentRow;
import com.triage.triage_backend.appointment.AppointmentRepository.SlotLock;
import com.triage.triage_backend.common.exception.ApiException;
import com.triage.triage_backend.security.Actor;
import com.triage.triage_backend.security.Role;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quy tắc nghiệp vụ đặt lịch + kiểm tra QUYỀN SỞ HỮU dữ liệu.
 *
 * Phân quyền theo vai trò ở controller (@PreAuthorize) 
 *  - ADMIN, RECEPTIONIST: thao tác mọi lịch hẹn
 *  - PATIENT: chỉ lịch hẹn của chính mình (người khác -> trả 404 để không lộ lịch đó có tồn tại)
 *  - DOCTOR: chỉ XEM lịch hẹn của chính mình
 *
 * Mỗi hàm ghi dữ liệu là MỘT transaction; lỗi ở bất kỳ bước nào thì mọi thay đổi bị rollback.
 * Thứ tự khóa để tránh deadlock: khóa LỊCH HẸN trước, rồi khóa các KHUNG GIỜ theo id tăng dần.
 */
@Service
public class AppointmentService {

    private static final String SLOT_AVAILABLE = "AVAILABLE";
    private static final String SLOT_BOOKED = "BOOKED";
    private static final String SCHEDULE_OPEN = "OPEN";
    private static final long NO_APPOINTMENT = -1L;

    private final AppointmentRepository repo;
    /** true: chỉ cho check-in đúng ngày hẹn. Đặt false khi thử nghiệm với lịch hẹn ở ngày khác. */
    private final boolean sameDayOnly;

    public AppointmentService(AppointmentRepository repo,
                              @Value("${app.checkin.same-day-only:true}") boolean sameDayOnly) {
        this.repo = repo;
        this.sameDayOnly = sameDayOnly;
    }

    // ================================================================ ĐẶT LỊCH

    @Transactional
    public AppointmentView book(Actor actor, AppointmentRequests.Book req) {
        requireActiveUser(actor.userId());

        if (actor.role() == Role.PATIENT) {
            // Bệnh nhân chỉ được đặt lịch cho chính mình, không tin patientId client gửi lên
            if (actor.patientId() == null || actor.patientId().longValue() != req.patientId().longValue()) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Bạn chỉ được đặt lịch cho chính mình");
            }
        } else if (!actor.isStaff()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vai trò của bạn không được đặt lịch");
        }

        if (!repo.patientExists(req.patientId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bệnh nhân " + req.patientId());
        }

        // Khóa dòng khung giờ rồi kiểm tra còn đặt được không
        SlotLock slot = lockBookableSlot(req.slotId());

        // Một bệnh nhân không thể có hai lịch trùng giờ
        requireNoOverlap(req.patientId(), slot, NO_APPOINTMENT);

        // Bác sĩ lấy từ khung giờ (không tin client), trạng thái ban đầu là PENDING
        long id = repo.insertAppointment(req.patientId(), slot.doctorId(), slot.slotId(),
                clean(req.reason()), AppointmentStatus.PENDING, null, actor.userId());
        repo.updateSlotStatus(slot.slotId(), SLOT_BOOKED);
        repo.insertHistory(id, null, AppointmentStatus.PENDING, "Đặt lịch mới", actor.userId());

        return view(id);
    }

    // ================================================================ XÁC NHẬN

    /** Chỉ nhân viên (ADMIN, RECEPTIONIST) được xác nhận lịch hẹn. */
    @Transactional
    public AppointmentView confirm(Actor actor, long id) {
        requireActiveUser(actor.userId());
        if (!actor.isStaff()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ nhân viên được xác nhận lịch hẹn");
        }

        AppointmentRow row = lockAppointment(id);
        AppointmentStatus from = AppointmentStatus.valueOf(row.status());
        requireTransition(from, AppointmentStatus.CONFIRMED);

        repo.updateStatus(id, AppointmentStatus.CONFIRMED);
        repo.insertHistory(id, from, AppointmentStatus.CONFIRMED, "Xác nhận lịch hẹn", actor.userId());
        return view(id);
    }

    // ================================================================ HỦY LỊCH

    @Transactional
    public AppointmentView cancel(Actor actor, long id, String reason) {
        requireActiveUser(actor.userId());
        AppointmentRow row = lockAppointment(id);
        requireCanModify(actor, row);

        AppointmentStatus from = AppointmentStatus.valueOf(row.status());
        requireTransition(from, AppointmentStatus.CANCELLED);

        String cleanReason = clean(reason);
        repo.markCancelled(id, cleanReason);
        // Trả khung giờ về trống để người khác đặt được
        repo.updateSlotStatus(row.slotId(), SLOT_AVAILABLE);
        repo.insertHistory(id, from, AppointmentStatus.CANCELLED, cleanReason, actor.userId());
        return view(id);
    }

    // ĐỔI LỊCH

    /**
     * Đổi lịch = hủy lịch cũ + tạo lịch mới trỏ về lịch cũ (rescheduled_from_id), trong CÙNG transaction.
     * Nhờ vậy không bao giờ xảy ra tình huống "đã hủy lịch cũ nhưng đặt lịch mới thất bại".
     */
    @Transactional
    public AppointmentView reschedule(Actor actor, long id, AppointmentRequests.Reschedule req) {
        requireActiveUser(actor.userId());

        AppointmentRow old = lockAppointment(id);
        requireCanModify(actor, old);

        AppointmentStatus from = AppointmentStatus.valueOf(old.status());
        if (from != AppointmentStatus.PENDING && from != AppointmentStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Chỉ đổi lịch được khi lịch hẹn đang PENDING hoặc CONFIRMED (hiện tại: " + from + ")");
        }

        long newSlotId = req.newSlotId();
        if (newSlotId == old.slotId()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Khung giờ mới trùng với khung giờ hiện tại");
        }

        // Khóa cả hai khung giờ theo thứ tự id tăng dần để hai người đổi lịch chéo nhau không deadlock
        repo.lockSlot(Math.min(old.slotId(), newSlotId));
        repo.lockSlot(Math.max(old.slotId(), newSlotId));

        SlotLock newSlot = lockBookableSlot(newSlotId);
        // Bỏ qua chính lịch đang đổi khi kiểm tra trùng giờ
        requireNoOverlap(old.patientId(), newSlot, old.id());

        String reasonText = clean(req.reason());
        String cancelNote = reasonText == null ? "Đổi lịch" : "Đổi lịch: " + reasonText;

        // 1) Hủy lịch cũ, trả slot cũ
        repo.markCancelled(old.id(), cancelNote);
        repo.updateSlotStatus(old.slotId(), SLOT_AVAILABLE);

        // 2) Tạo lịch mới giữ nguyên trạng thái cũ (PENDING hoặc CONFIRMED), bác sĩ theo slot mới
        long newId = repo.insertAppointment(old.patientId(), newSlot.doctorId(), newSlot.slotId(),
                old.reason(), from, old.id(), actor.userId());
        repo.updateSlotStatus(newSlot.slotId(), SLOT_BOOKED);

        // 3) Ghi lịch sử cho cả hai lịch hẹn
        repo.insertHistory(old.id(), from, AppointmentStatus.CANCELLED,
                "Đổi lịch sang lịch hẹn #" + newId, actor.userId());
        repo.insertHistory(newId, null, from, "Đổi lịch từ lịch hẹn #" + old.id(), actor.userId());

        return view(newId);
    }

    // ================================================================ CHECK-IN (module checkin gọi vào đây)

    /** Kết quả trả cho module check-in: đủ thông tin để tạo lượt khám và cấp số thứ tự. */
    public record CheckinTarget(long appointmentId, long patientId, long doctorId,
                                long departmentId, Long roomId, LocalDateTime startAt) { }

    /**
     * Chuyển lịch hẹn CONFIRMED -> CHECKED_IN và ghi lịch sử.
     * Module check-in gọi hàm này thay vì tự sửa bảng appointments, để MỌI quy tắc của lịch hẹn
     * nằm ở một chỗ. Hàm chạy chung transaction với check-in (@Transactional mặc định REQUIRED):
     * nếu bước tạo lượt khám/cấp số phía sau thất bại thì trạng thái lịch hẹn cũng được hoàn lại.
     */
    @Transactional
    public CheckinTarget checkInAppointment(Actor actor, long appointmentId) {
        requireActiveUser(actor.userId());
        if (!actor.isStaff()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ nhân viên được check-in");
        }

        AppointmentRow row = lockAppointment(appointmentId);
        AppointmentStatus from = AppointmentStatus.valueOf(row.status());
        if (from == AppointmentStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Lịch hẹn chưa được xác nhận, hãy xác nhận lịch trước khi check-in");
        }
        if (from == AppointmentStatus.CHECKED_IN) {
            throw new ApiException(HttpStatus.CONFLICT, "Lịch hẹn này đã được check-in");
        }
        requireTransition(from, AppointmentStatus.CHECKED_IN);

        AppointmentRepository.CheckinInfo info = repo.findCheckinInfo(appointmentId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch hẹn " + appointmentId));
        if (info.departmentId() == null) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Bác sĩ của lịch hẹn chưa thuộc khoa nào nên không xác định được khoa tiếp nhận");
        }
        if (sameDayOnly && !info.startAt().toLocalDate().equals(LocalDate.now())) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ được check-in trong ngày hẹn ("
                    + info.startAt().toLocalDate() + ")");
        }

        repo.updateStatus(appointmentId, AppointmentStatus.CHECKED_IN);
        repo.insertHistory(appointmentId, from, AppointmentStatus.CHECKED_IN,
                "Check-in tại quầy tiếp nhận", actor.userId());

        return new CheckinTarget(appointmentId, info.patientId(), info.doctorId(),
                info.departmentId(), info.roomId(), info.startAt());
    }

    // ================================================================ TRA CỨU

    @Transactional(readOnly = true)
    public AppointmentView get(Actor actor, long id) {
        AppointmentView v = view(id);
        if (!canView(actor, v.patientId(), v.doctorId())) {
            // 404 thay vì 403: không tiết lộ lịch hẹn của người khác có tồn tại hay không
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch hẹn " + id);
        }
        return v;
    }

    /**
     * Bộ lọc bị ép theo vai trò: bệnh nhân luôn chỉ thấy lịch của mình, bác sĩ chỉ thấy lịch của mình,
     * bất kể client gửi patientId/doctorId nào. Nhân viên dùng đúng bộ lọc đã gửi.
     */
    @Transactional(readOnly = true)
    public List<AppointmentView> search(Actor actor, Long patientId, Long doctorId, LocalDate date,
                                        AppointmentStatus status) {
        Long effectivePatient = patientId;
        Long effectiveDoctor = doctorId;
        if (actor.role() == Role.PATIENT) {
            if (actor.patientId() == null) return List.of();
            effectivePatient = actor.patientId();
        } else if (actor.role() == Role.DOCTOR) {
            if (actor.employeeId() == null) return List.of();
            effectiveDoctor = actor.employeeId();
        }
        return repo.search(effectivePatient, effectiveDoctor, date, status);
    }

    // ================================================================ KIỂM TRA QUYỀN SỞ HỮU

    private boolean canView(Actor actor, long patientId, long doctorId) {
        return switch (actor.role()) {
            case ADMIN, RECEPTIONIST -> true;
            case PATIENT -> actor.patientId() != null && actor.patientId().longValue() == patientId;
            case DOCTOR -> actor.employeeId() != null && actor.employeeId().longValue() == doctorId;
        };
    }

    /** Ai được sửa (hủy/đổi) lịch: nhân viên, hoặc đúng bệnh nhân chủ lịch. Bác sĩ không được sửa. */
    private void requireCanModify(Actor actor, AppointmentRow row) {
        if (actor.isStaff()) return;
        if (actor.role() == Role.PATIENT) {
            if (actor.patientId() != null && actor.patientId().longValue() == row.patientId()) return;
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch hẹn " + row.id());
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền sửa lịch hẹn này");
    }

    // ================================================================ HÀM PHỤ

    /** Khóa slot và bảo đảm slot đó còn đặt được. Ném 404/409/400 nếu không. */
    private SlotLock lockBookableSlot(long slotId) {
        SlotLock slot = repo.lockSlot(slotId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy khung giờ " + slotId));

        if (!SCHEDULE_OPEN.equals(slot.scheduleStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Lịch làm việc của bác sĩ đã đóng hoặc đã bị hủy");
        }
        if (!slot.doctorActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "Bác sĩ không còn nhận lịch");
        }
        if (!SLOT_AVAILABLE.equals(slot.slotStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Khung giờ đã được đặt hoặc đang bị khóa");
        }
        if (!slot.startAt().isAfter(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể đặt khung giờ đã qua");
        }
        return slot;
    }

    private void requireNoOverlap(long patientId, SlotLock slot, long ignoreAppointmentId) {
        if (repo.patientHasOverlap(patientId, slot.startAt(), slot.endAt(), ignoreAppointmentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Bệnh nhân đã có lịch hẹn khác trùng thời gian");
        }
    }

    private void requireTransition(AppointmentStatus from, AppointmentStatus to) {
        if (!from.canMoveTo(to)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Không thể chuyển trạng thái từ " + from + " sang " + to);
        }
    }

    private AppointmentRow lockAppointment(long id) {
        return repo.lockAppointment(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch hẹn " + id));
    }

    private AppointmentView view(long id) {
        return repo.findViewById(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch hẹn " + id));
    }

    /** Token còn hạn nhưng tài khoản đã bị khóa/xóa thì không cho ghi dữ liệu. */
    private void requireActiveUser(long userId) {
        if (!repo.userActive(userId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại hoặc đã bị khóa");
        }
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
