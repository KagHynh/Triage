package com.triage.triage_backend.intake;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class IntakeDtos {
	private IntakeDtos() {}
	
	//xuly khai bao trieu chung 
	public record SymptomRequest(
			 @NotBlank(message = "Phải nhập lý do khám / triệu chứng chính")
	            @Size(max = 2000, message = "Triệu chứng tối đa 2000 ký tự") String chiefComplaint,
	            @Size(max = 255, message = "Thời điểm khởi phát tối đa 255 ký tự") String onset,
	            @DecimalMin(value = "0", message = "Thời gian kéo dài không được âm")
	            @DecimalMax(value = "8760", message = "Thời gian kéo dài tối đa 8760 giờ (1 năm)") BigDecimal durationHours,
	            @Min(value = 0, message = "Điểm đau từ 0 đến 10")
	            @Max(value = 10, message = "Điểm đau từ 0 đến 10") Integer painScore,
	            Map<String, Object> structuredAnswers) { }

	  public record SymptomView(long id, long visitId, String chiefComplaint, String onset,
              BigDecimal durationHours, Integer painScore, String structuredAnswers,
              String source, long createdBy, LocalDateTime createdAt) { }
	  
	  
	  //xuly sinh hieu
	  public record VitalRequest(
	            @DecimalMin(value = "30.0", message = "Nhiệt độ từ 30 đến 45 °C")
	            @DecimalMax(value = "45.0", message = "Nhiệt độ từ 30 đến 45 °C") BigDecimal temperatureC,
	            @Min(value = 20, message = "Nhịp tim từ 20 đến 300 lần/phút")
	            @Max(value = 300, message = "Nhịp tim từ 20 đến 300 lần/phút") Integer heartRate,
	            @Min(value = 40, message = "Huyết áp tâm thu từ 40 đến 300 mmHg")
	            @Max(value = 300, message = "Huyết áp tâm thu từ 40 đến 300 mmHg") Integer systolicBp,
	            @Min(value = 20, message = "Huyết áp tâm trương từ 20 đến 200 mmHg")
	            @Max(value = 200, message = "Huyết áp tâm trương từ 20 đến 200 mmHg") Integer diastolicBp,
	            @Min(value = 4, message = "Nhịp thở từ 4 đến 80 lần/phút")
	            @Max(value = 80, message = "Nhịp thở từ 4 đến 80 lần/phút") Integer respRate,
	            @Min(value = 0, message = "SpO2 từ 0 đến 100 %")
	            @Max(value = 100, message = "SpO2 từ 0 đến 100 %") Integer spo2,
	            @DecimalMin(value = "0.5", message = "Cân nặng từ 0,5 đến 500 kg")
	            @DecimalMax(value = "500", message = "Cân nặng từ 0,5 đến 500 kg") BigDecimal weightKg,
	            @DecimalMin(value = "20", message = "Chiều cao từ 20 đến 260 cm")
	            @DecimalMax(value = "260", message = "Chiều cao từ 20 đến 260 cm") BigDecimal heightCm) { }
	  
	  public record VitalView(long id, long visitId, BigDecimal temperatureC, Integer heartRate,
              Integer systolicBp, Integer diastolicBp, Integer respRate, Integer spo2,
              BigDecimal weightKg, BigDecimal heightCm, long measuredBy,
              LocalDateTime measuredAt) { }




	
}
