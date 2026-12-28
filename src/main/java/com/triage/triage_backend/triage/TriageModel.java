package com.triage.triage_backend.triage;

public  final class TriageModel {
	 private TriageModel() { }
	 
	 //Một thuật ngữ triệu chứng chuẩn trong từ điển (bảng symptom_terms)
	 public record Term(long id, String code, String nameVi) { }
	 
	 /*Một triệu chứng được nhận diện trong văn bản.
	     phrase = cụm từ (đã chuẩn hóa) khớp trong văn bản; negated = true nếu bị phủ định ("không sốt"). */
	 public record Matched(String code, String nameVi, String phrase, boolean negated) { }
	 
	 /* Dữ kiện của một ca để đánh giá quy tắc: văn bản triệu chứng + các chỉ số (null = chưa đo/chưa biết).
	     * Tên trường trong quy tắc JSON tương ứng: temperature_c, heart_rate, systolic_bp, diastolic_bp,
	     * resp_rate, spo2, pain_score, age_years, duration_hours.*/
	 public record Facts(String text, Integer ageYears, Double temperatureC, Integer heartRate,
             Integer systolicBp, Integer diastolicBp, Integer respRate, Integer spo2,Integer painScore, Double durationHours) {
		 public boolean hasVitals() {
			 return temperatureC != null || heartRate != null || systolicBp != null|| diastolicBp != null || respRate != null || spo2 != null;
		 }
	 }
	 //Một quy tắc cảnh báo đã được kích hoạt, kèm bằng chứng (dữ liệu nào làm nó kích hoạt
	 public record Hit(String ruleId, String title, String severity, String rationale, String evidence) { }
}	
