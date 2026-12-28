package com.triage.triage_backend.triage;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.triage.triage_backend.triage.TriageModel.Facts;
import com.triage.triage_backend.triage.TriageModel.Hit;

/* Cú pháp quy tắc: "all" = tất cả điều kiện đúng; "any" = ít nhất một điều kiện đúng; có cả hai thì phải
 * thỏa cả hai. Điều kiện là {"field","op","value"} (chỉ số) hoặc {"symptom":"ma"} (triệu chứng KHÔNG bị phủ định).
 * Chỉ số chưa có (null) làm điều kiện đó KHÔNG đúng và được ghi vào unknown để báo "thiếu dữ liệu".
 */
public final class RuleEngine {
	private static final Set<String> OPS =Set.of( "<" ,"<=", ">", ">=" , "==");
	private static final Map<String, String> LABEL =Map.of("temperature_c", "Nhiệt độ",
            "heart_rate", "Nhịp tim",
            "systolic_bp", "Huyết áp tâm thu",
            "diastolic_bp", "Huyết áp tâm trương",
            "resp_rate", "Nhịp thở",
            "spo2", "SpO2",
            "pain_score", "Điểm đau",
            "age_years", "Tuổi",
            "duration_hours", "Thời gian kéo dài (giờ)");
	private RuleEngine() {}
	
	public static List<Hit> evaluate(JsonNode root , Facts f, Set<String> symptomCodes , Map<String, String> symptomNames, Set<String> unknown) 
	{
		List<Hit>hits= new ArrayList<>();
		for(JsonNode rule : root.path("rule"))
		{
			List<String> evidence = new ArrayList<String>();
			
			boolean allOk=true;
			for(JsonNode c :root.path("all"))
			{
				String e =test(c,f,symptomCodes,symptomNames,unknown);
				if(e==null)
					allOk=false;
				evidence.add(e);
			}
			if(!allOk) continue;
			JsonNode any =rule.path("any");
			if(any.isArray()&& any.size()>0)
			{
				List<String>satisfied = new ArrayList<String>();
				for(JsonNode c : any)
				{
					String e = test(c,f,symptomCodes,symptomNames,unknown);
					if(e!=null)
						satisfied.add(e);
				}
				if(satisfied.isEmpty()) continue;
				evidence.addAll(satisfied);
			}
			if(evidence.isEmpty())continue; // TH 	quy tac rong thi bo qua
			 hits.add(new Hit(rule.path("id").asText(), rule.path("title").asText(), rule.path("severity").asText("RED"), rule.path("rationale").asText(""),
					 String.join("; ", evidence)));
		}	
		return  hits;
		
	}
	
	private static String test (JsonNode c , Facts f, Set<String> codes, Map<String, String> names, Set<String>unknown)
	{
		if(c.hasNonNull("symptom"))
		{
			String code = c.get("symptom").asText();
			 return codes.contains(code) ? "triệu chứng: " + names.getOrDefault(code, code) : null;
		}
		String field = c.path("field").asText();
		Double v = value(f,field);
		if(v==null)
		{
			unknown.add(field);
			return null;
		}
		String op = c.path("op").asText();
		double limit= c.path("value").asDouble();
		 return compare(v, op, limit)? LABEL.getOrDefault(field, field) + " = " + fmt(v) + " (điều kiện " + op + " " + fmt(limit) + ")": null;
	}
	private static Double value(Facts f, String field) {
        return switch (field) {
            case "temperature_c" -> f.temperatureC();
            case "heart_rate" -> num(f.heartRate());
            case "systolic_bp" -> num(f.systolicBp());
            case "diastolic_bp" -> num(f.diastolicBp());
            case "resp_rate" -> num(f.respRate());
            case "spo2" -> num(f.spo2());
            case "pain_score" -> num(f.painScore());
            case "age_years" -> num(f.ageYears());
            case "duration_hours" -> f.durationHours();
            default -> null;
        };
    }
	private static Double num(Integer i) {
        return i == null ? null : i.doubleValue();
    }
	
	 private static boolean compare(double a, String op, double b) {
	        return switch (op) 
	        {
	            case "<" -> a < b;
	            case "<=" -> a <= b;
	            case ">" -> a > b;
	            case ">=" -> a >= b;
	            case "==" -> a == b;
	            default -> false;
	        };
	    }

	    private static String fmt(double v) {
	        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
	    }
	    
//KT CU PHAP BO QUY TAC

//khi admin tạo bộ quy tắc mới: trả về danh sách lỗi (rỗng = hợp lệ).
	    
	    public static List<String> validate(JsonNode root) {
	        List<String> errors = new ArrayList<>();
	        if (root == null || !root.isObject() || !root.path("rules").isArray() || root.path("rules").isEmpty()) {
	            errors.add("Thiếu mảng \"rules\" hoặc mảng rỗng");
	            return errors;
	        }
	        Set<String> ids = new HashSet<>();
	        for (JsonNode rule : root.get("rules")) {
	            String id = rule.path("id").asText("");
	            if (id.isBlank()) errors.add("Có quy tắc thiếu \"id\"");
	            else if (!ids.add(id)) errors.add("Trùng id quy tắc: " + id);
	            if (rule.path("title").asText("").isBlank()) errors.add("Quy tắc " + id + " thiếu \"title\"");

	            int conditions = 0;
	            for (String key : List.of("all", "any")) {
	                JsonNode arr = rule.path(key);
	                if (arr.isMissingNode()) continue;
	                if (!arr.isArray()) {
	                    errors.add("Quy tắc " + id + ": \"" + key + "\" phải là mảng");
	                    continue;
	                }
	                for (JsonNode c : arr) {
	                    conditions++;
	                    String e = checkCondition(c);
	                    if (e != null) errors.add("Quy tắc " + id + ": " + e);
	                }
	            }
	            if (conditions == 0) errors.add("Quy tắc " + id + " không có điều kiện nào");
	        }
	        return errors;
	    }

	    private static String checkCondition(JsonNode c) {
	        if (c.has("symptom")) {
	            return c.path("symptom").asText("").isBlank() ? "\"symptom\" không được rỗng" : null;
	        }
	        if (!LABEL.containsKey(c.path("field").asText())) {
	            return "field không hợp lệ: " + c.path("field").asText("(thiếu)");
	        }
	        if (!OPS.contains(c.path("op").asText())) {
	            return "op không hợp lệ: " + c.path("op").asText("(thiếu)") + " (chỉ nhận < <= > >= ==)";
	        }
	        if (!c.path("value").isNumber()) {
	            return "value phải là số";
	        }
	        return null;
	    }
	
	
}
