package com.triage.triage_backend.intake;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;

import com.triage.triage_backend.audtit.AuditService;
import com.triage.triage_backend.checkin.VisitRepository;
import com.triage.triage_backend.checkin.VisitStatus;
import com.triage.triage_backend.checkin.VisitView;
import com.triage.triage_backend.common.exception.ApiException;
import com.triage.triage_backend.intake.IntakeDtos.SymptomView;
import com.triage.triage_backend.intake.IntakeDtos.SymptomRequest;
import com.triage.triage_backend.intake.IntakeDtos.VitalRequest;
import com.triage.triage_backend.intake.IntakeDtos.VitalView;
import com.triage.triage_backend.security.Actor;
import com.triage.triage_backend.security.Role;


// Ghi chi so sinh ton cua tung luot  vao table (visit) 
// Luu y : Sinh hiệu: chỉ nhân viên (đây là số đo tại quầy, bệnh nhân không tự nhập)
// Chỉ ghi được khi lượt khám còn mở

@Service	
public class IntakeService {
	private static final int MAX_JSON_CHARS = 20_000;
	
	private final IntakeRepository repo;
	private final VisitRepository visits;
	private final AuditService audit;
	private final ObjectMapper mapper;
	
	public IntakeService (IntakeRepository repo, VisitRepository visits, AuditService audit, ObjectMapper mapper)
	{
		this.repo=repo;
		this.visits=visits;
		this.audit=audit;
		this.mapper=mapper;
		
	}
	
	@Transactional // Trieu chung
	public SymptomView addSymptom(Actor actor, long visitId, SymptomRequest req) 
	{
		requireActiveUser(actor);
        VisitView visit = loadVisit(visitId);
        requireOwnerOrStaff(actor, visit, false);
        requireOpen(visit);
        
        String source = actor.role() == Role.PATIENT ? "PATIENT" : "STAFF";
        long id = repo.insertSymptom(visitId, req.chiefComplaint().trim(), clean(req.onset()),
                req.durationHours(), req.painScore(), toJson(req.structuredAnswers()), source, actor.userId());
        
        audit.log(actor.userId(), "INTAKE_SYMPTOM", "visit", visitId, null,
                Map.of("symptomReportId", id, "source", source));

        return repo.listsymptoms(visitId).stream().filter(s -> s.id() == id).findFirst().orElseThrow();

	}
	
	@Transactional(readOnly = true)
    public List<SymptomView> symptoms(Actor actor, long visitId)
	{
        requireOwnerOrStaff(actor, loadVisit(visitId), true);
        return repo.listsymptoms(visitId);
    }

	@Transactional //Sinh Hieu
	
    public VitalView addVitals(Actor actor, long visitId, VitalRequest req)
	{
        requireActiveUser(actor);
        if (!actor.isStaff()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Chỉ nhân viên được nhập chỉ số sinh tồn");
        }
        VisitView visit = loadVisit(visitId);
        requireOpen(visit);

        boolean any = req.temperatureC() != null || req.heartRate() != null || req.systolicBp() != null
                || req.diastolicBp() != null || req.respRate() != null || req.spo2() != null
                || req.weightKg() != null || req.heightCm() != null;
        if (!any) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phải nhập ít nhất một chỉ số");
        }
        if (req.systolicBp() != null && req.diastolicBp() != null
                && req.diastolicBp() >= req.systolicBp()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Huyết áp tâm trương phải nhỏ hơn huyết áp tâm thu");
        }

        long id = repo.insertVital(visitId, req.temperatureC(), req.heartRate(), req.systolicBp(),
                req.diastolicBp(), req.respRate(), req.spo2(), req.weightKg(), req.heightCm(), actor.userId());
        audit.log(actor.userId(), "INTAKE_VITALS", "visit", visitId, null, Map.of("vitalSignId", id));

        return repo.listVitals(visitId).stream().filter(v -> v.id() == id).findFirst().orElseThrow();
    }
	
	@Transactional(readOnly = true)
    public List<VitalView> Vitals(Actor actor, long visitId)
	{
        requireOwnerOrStaff(actor, loadVisit(visitId), true);
        return repo.listVitals(visitId);
    }

	//
	
	private VisitView loadVisit(long visitId) 
	{
        return visits.findViewById(visitId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lượt khám " + visitId));
    }
	
	private void requireOwnerOrStaff(Actor actor, VisitView visit, boolean allowDoctor)
	{
        if (actor.isStaff()) return;
        if (actor.role() == Role.PATIENT) {
            if (actor.patientId() != null && actor.patientId().longValue() == visit.patientId()) return;
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy lượt khám " + visit.id());
        }
        if (allowDoctor && actor.role() == Role.DOCTOR) return;
        throw new ApiException(HttpStatus.FORBIDDEN, "Bạn không có quyền thao tác dữ liệu này");
    }
	
	private void requireOpen(VisitView visit) 
	{
	        boolean open = VisitStatus.WAITING.name().equals(visit.status())|| VisitStatus.IN_PROGRESS.name().equals(visit.status());
	        if (!open) {
	            throw new ApiException(HttpStatus.CONFLICT,"Lượt khám đã kết thúc (" + visit.status() + "), không thể ghi thêm dữ liệu");
	        }
	    }
	
	private void requireActiveUser(Actor actor)
	{
        if (!visits.userActive(actor.userId())) 
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại hoặc đã bị khóa");
        
    }
	
	 private String toJson(Map<String, Object> answers) 
	 {
	        
	        try {
	            String json = mapper.writeValueAsString(answers);
	            if (json.length() > MAX_JSON_CHARS) {
	                throw new ApiException(HttpStatus.BAD_REQUEST, "structuredAnswers quá lớn (tối đa 20.000 ký tự)");
	            }
	            return json;
	        } catch (JsonProcessingException e) {
	            throw new ApiException(HttpStatus.BAD_REQUEST, "structuredAnswers không hợp lệ");
	        }
	    }

	  private static String clean(String s) 
	    {
	        if (s == null) return null;
	        String t = s.trim();
	        return t.isEmpty() ? null : t;
	    }


	
}
