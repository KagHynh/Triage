package com.triage.triage_backend.triage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.triage.triage_backend.audtit.AuditService;
import com.triage.triage_backend.common.exception.ApiException;
import com.triage.triage_backend.security.Actor;
import com.triage.triage_backend.triage.RuleSetRepository.RuleSetRow;
import com.triage.triage_backend.triage.RuleSetRepository.RuleSetSummary;
import com.triage.triage_backend.triage.TriageModel.Facts;
import com.triage.triage_backend.triage.TriageModel.Hit;
import com.triage.triage_backend.triage.TriageModel.Matched;

//Ghép các chức năng core đã làm: chuẩn hóa -> nhận diện triệu chứng -> quy tắc cảnh báo -> cổng kiểm soát.
// Cũng quản lý PHIÊN BẢN bộ quy tắc: tạo bản nháp, kiểm tra cú pháp, kích hoạt (có người phê duyệt).
//Nguyên tắc an toàn: KHÔNG có bộ quy tắc ACTIVE thì từ chối phân luồng (lỗi 409) thay vì lặng lẽ coi
// mọi ca là bình thường ("fail closed").

@Service
public class RuleService {
	public record RuleResult(int ruleVersion,String normalizedText, List<Matched> symptoms, List<Hit> hits, 
							 String route, List<String>missingInfo,List<String>unknownFields) {}
	public record ActiveRules(int version, String status, JsonNode rules) { }

    private final RuleSetRepository ruleSets;
    private final SymptomVocabulary vocabulary;
    private final ObjectMapper mapper;
    private final AuditService audit;

    public RuleService(RuleSetRepository ruleSets, SymptomVocabulary vocabulary, ObjectMapper mapper,
                       AuditService audit) {
        this.ruleSets = ruleSets;
        this.vocabulary = vocabulary;
        this.mapper = mapper;
        this.audit = audit;
    }
    
//Danh gia mot ca 
    @Transactional(readOnly = true)
    public RuleResult evaluate(Facts facts)
    {
    	RuleSetRow active = ruleSets.active().orElseThrow(()-> new ApiException(HttpStatus.CONFLICT,
    			"Chưa có bộ quy tắc cảnh báo nào ở trạng thái ACTIVE; hệ thống từ chối phân luồng để bảo đảm an toàn"));
    			String normalized = InputNormalizer.normalizePatientInput(facts.text());
    			List<Matched> matched = SymptomExtractor.extract(normalized, vocabulary.phraseIndex());
    			
    			// chi co cac trieu chung khog bi phu dinh moi duoc dung de kich hoat quy tat
    			
    			Set<String> codes = new LinkedHashSet<String>();
    			Map<String, String> names = new HashMap<String, String>();
    			
    			for(Matched m : matched)
    			{
    				if(!m.negated())
    					codes.add(m.code());
    				names.putIfAbsent(m.code(), m.nameVi());
    			}
    			Set<String> unknown = new LinkedHashSet<String>();
    			List<Hit>hits = RuleEngine.evaluate(parse(active.content()), facts, codes, names, unknown);
    			
    			List<String> missing = new ArrayList<>();
    	        if (normalized.isBlank()) missing.add("symptoms");
    	        if (!facts.hasVitals()) missing.add("vital_signs");

    	        return new RuleResult(active.version(), normalized, matched, hits,TriageGate.checkTriageRoute(hits), missing, new ArrayList<>(unknown));
    }
    
    @Transactional(readOnly = true)
    public ActiveRules active()
    {
    	RuleSetRow row = ruleSets.active().orElseThrow(()-> new ApiException(HttpStatus.NOT_FOUND,  "Chưa có bộ quy tắc nào đang ACTIVE"));
    	return new ActiveRules(row.version(), row.status(), parse(row.content()));
    }
    
// Phien ban danh cho admin
    @Transactional(readOnly = true)
    public List<RuleSetSummary> list()
    {
    	return ruleSets.list();
    }
    
 // tao 1 ban nhap : Kiem tra cac cu phap , gan so moi nhat cho phien ban   , can duoc kich hoat 
    @Transactional
    public RuleSetSummary createDraft(Actor actor, JsonNode content)
    {
    	List<String> errors =RuleEngine.validate(content);
    	
    	if(!errors.isEmpty())
    		throw new ApiException(HttpStatus.BAD_REQUEST,"Bộ quy tắc không hợp lệ: " + String.join("; ", errors));
    	
    	int version = ruleSets.nextVersion();
    	long id = ruleSets.insertDraft(version, content.toString(), actor.userId());
    	
    	audit.log(actor.userId(), "RULESET_CREATE", "red_flag_rule_set", id, null, Map.of("version", version));
    	return summaryOf(version);
    	
    }
// kich hoat ( phe duyet 1 phien ban) : ban dang active -> retired      
    @Transactional
    public RuleSetSummary activate(Actor actor, int version) {
        RuleSetRow row = ruleSets.findByVersion(version).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên bản quy tắc " + version));
        if ("ACTIVE".equals(row.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "Phiên bản " + version + " đã đang ACTIVE");
        }
        // Kiểm tra lại cú pháp trước khi cho áp dụng, phòng khi dữ liệu bị sửa tay trong DB
        List<String> errors = RuleEngine.validate(parse(row.content()));
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bộ quy tắc không hợp lệ: " + String.join("; ", errors));
        }
        ruleSets.retireActive();
        ruleSets.activate(version, actor.userId());
        audit.log(actor.userId(), "RULESET_ACTIVATE", "red_flag_rule_set", row.id(),
                Map.of("status", row.status()), Map.of("status", "ACTIVE", "version", version));
        return summaryOf(version);
    }
    
// Ham bo sung 
    private RuleSetSummary summaryOf(int version) {
        return ruleSets.list().stream().filter(s -> s.version() == version).findFirst().orElseThrow();
    }

    private JsonNode parse(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Bộ quy tắc trong DB không phải JSON hợp lệ");
        }
    }
    
}
