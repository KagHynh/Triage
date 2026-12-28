package com.triage.triage_backend.checkin;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import com.triage.triage_backend.appointment.AppointmentService;
import com.triage.triage_backend.appointment.AppointmentService.CheckinTarget;
import com.triage.triage_backend.common.exception.ApiException;
import com.triage.triage_backend.queue.QueueService;
import com.triage.triage_backend.queue.TicketView;
import com.triage.triage_backend.security.Actor;
import com.triage.triage_backend.security.Role;

@Service
public class CheckinService 
{
	private static final String ARRIVAL_APPOINTMENT = "APPOINTMENT";
    private static final String ARRIVAL_WALK_IN = "WALK_IN";
    
    private  final VisitRepository visits;
    private final AppointmentService appointments;
    private final QueueService queue;

    public CheckinService(VisitRepository visits, AppointmentService appointments, QueueService queue) 
    {
        this.visits = visits;
        this.appointments = appointments;
        this.queue = queue;
    }
  @Transactional
  public VisitDetail checkin(Actor actor,CheckinRequest.Create req)
  {
	  
	  if(!visits.userActive(actor.userId()))
		  throw new ApiException(HttpStatus.UNAUTHORIZED,"Tài khoản không tồn tại hoặc đã bị khóa");
	  
	  boolean byAppointment = req.appointmentId() != null;
      boolean hasWalkInFields = req.patientId() != null || req.departmentId() != null;
     
      if (byAppointment && hasWalkInFields) 
    	  throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ gửi appointmentId (theo lịch hẹn) HOẶC patientId + departmentId (vãng lai), không gửi cả hai");
      
      if (!byAppointment && (req.patientId()== null || req.departmentId() == null))
    	  throw new ApiException(HttpStatus.BAD_REQUEST," appointmentId, hoặc patientId và departmentId cho khách vãng lai");
      
      long patientId;
      long departmentId;
      Long roomId;
      Long appointmentId;
      String arrivalType;
      if (byAppointment) 
      {
          CheckinTarget target = appointments.checkInAppointment(actor, req.appointmentId());
          patientId = target.patientId();
          departmentId = target.departmentId();
          roomId = target.roomId();
          appointmentId = target.appointmentId();
          arrivalType = ARRIVAL_APPOINTMENT;
      } 
      else
      {
    	 if(!visits.patientExists(req.patientId())) 
              throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy bệnh nhân " + req.patientId());
          
          if (!visits.departmentActive(req.departmentId())) 
              throw new ApiException(HttpStatus.NOT_FOUND,
                      "Không tìm thấy khoa " + req.departmentId() + " hoặc khoa không còn hoạt động");
          
          patientId = req.patientId();
          departmentId = req.departmentId();
          roomId = null;
          appointmentId = null;
          arrivalType = ARRIVAL_WALK_IN;
      }
       // rang buoc lich kham (1 benh nhan ko co 2 lich kham )
      if (visits.hasOpenVisit(patientId))
    	  throw new ApiException(HttpStatus.CONFLICT, "Bệnh nhân đang có lượt khám chưa hoàn tất");

      long visitId = visits.insertVisit(patientId, appointmentId, arrivalType, actor.userId(),departmentId, VisitStatus.WAITING);
      TicketView ticket = queue.issueTicket(visitId, departmentId, roomId, QueueService.PRIORITY_NORMAL);
      
	return new VisitDetail(visits.findViewById(visitId).orElseThrow(), ticket);
  }
  
  @Transactional(readOnly = true)
  public VisitDetail VisitDetail(Actor actor, long id) 
  {
	  VisitView visit = visits.findViewById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
			  															"Không tìm thấy lượt khám " + id));
	  if (actor.role() == Role.PATIENT) {
          boolean owner = actor.patientId() != null && actor.patientId().longValue() == visit.patientId();
	  
	  } 
	  else if (!actor.isStaff()) {
		  throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền xem lượt khám");
	}
	  return new VisitDetail(visit, queue.currentTicket(id).orElse(null));
  }
  
  @Transactional(readOnly = true)
  public List<VisitView> search(Actor actor, LocalDate date, Long departmentId, Long patientId, VisitStatus status) 
  {
	  if (!actor.isStaff()) 
		  throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ nhân viên được xem danh sách lượt khám");

	  return visits.search(date != null ? date : LocalDate.now(), departmentId, patientId, status);
  }
}
