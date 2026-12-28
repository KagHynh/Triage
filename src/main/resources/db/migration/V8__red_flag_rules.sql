-- V8: bo quy tac canh bao (red flag) version 1, luu dang JSON trong bang red_flag_rule_sets.
-- DAY LA BO QUY TAC MINH HOA cho do an (du lieu gia lap). Can chuyen gia y te ra soat truoc khi dung that.
-- Cach doc: "all" = TAT CA dieu kien phai dung; "any" = it nhat MOT dieu kien dung; co ca hai thi phai thoa ca hai.
-- Dieu kien: {"field":..., "op":..., "value":...} (chi so) hoac {"symptom":"ma_trieu_chung"} (khong bi phu dinh).

-- [SUA] ACTIVE bat buoc co nguoi duyet (CHECK ck_rule_sets_approval o V5). Seed dung tai khoan admin lam nguoi duyet demo.
INSERT INTO red_flag_rule_sets (version, content, status, created_by, approved_by, approved_at)
VALUES (1, $json$
{
  "description": "Bộ quy tắc minh họa cho đồ án (dữ liệu giả lập). Cần chuyên gia y tế rà soát trước khi dùng thực tế.",
  "rules": [
    {"id": "RF01", "title": "SpO2 thấp", "severity": "RED",
     "rationale": "SpO2 dưới 92% gợi ý thiếu oxy máu, cần xem ngay",
     "all": [{"field": "spo2", "op": "<", "value": 92}]},

    {"id": "RF02", "title": "Huyết áp tâm thu thấp", "severity": "RED",
     "rationale": "Huyết áp tâm thu dưới 90 mmHg có thể là tụt huyết áp",
     "all": [{"field": "systolic_bp", "op": "<", "value": 90}]},

    {"id": "RF03", "title": "Nhịp tim bất thường", "severity": "RED",
     "rationale": "Nhịp tim trên 130 hoặc dưới 40 lần/phút",
     "any": [{"field": "heart_rate", "op": ">", "value": 130},
             {"field": "heart_rate", "op": "<", "value": 40}]},

    {"id": "RF04", "title": "Nhịp thở bất thường", "severity": "RED",
     "rationale": "Nhịp thở trên 30 hoặc dưới 8 lần/phút",
     "any": [{"field": "resp_rate", "op": ">", "value": 30},
             {"field": "resp_rate", "op": "<", "value": 8}]},

    {"id": "RF05", "title": "Nhiệt độ bất thường", "severity": "RED",
     "rationale": "Sốt từ 40 độ trở lên hoặc hạ thân nhiệt dưới 35 độ",
     "any": [{"field": "temperature_c", "op": ">=", "value": 40},
             {"field": "temperature_c", "op": "<", "value": 35}]},

    {"id": "RF06", "title": "Trẻ nhỏ có sốt", "severity": "RED",
     "rationale": "Trẻ dưới 3 tuổi sốt từ 38 độ cần được xem sớm",
     "all": [{"field": "age_years", "op": "<", "value": 3},
             {"field": "temperature_c", "op": ">=", "value": 38}]},

    {"id": "RF07", "title": "Đau ngực", "severity": "RED",
     "rationale": "Đau ngực cần nhân viên y tế đánh giá ngay",
     "all": [{"symptom": "chest_pain"}]},

    {"id": "RF08", "title": "Dấu hiệu thần kinh cấp", "severity": "RED",
     "rationale": "Méo miệng, nói khó hoặc yếu liệt tay chân gợi ý đột quỵ",
     "any": [{"symptom": "facial_droop"}, {"symptom": "speech_difficulty"}, {"symptom": "limb_weakness"}]},

    {"id": "RF09", "title": "Mất ý thức, co giật hoặc chảy máu nhiều", "severity": "RED",
     "rationale": "Cần xử trí khẩn cấp",
     "any": [{"symptom": "loss_of_consciousness"}, {"symptom": "seizure"}, {"symptom": "severe_bleeding"}]},

    {"id": "RF10", "title": "Đau dữ dội", "severity": "RED",
     "rationale": "Điểm đau từ 9/10 trở lên",
     "all": [{"field": "pain_score", "op": ">=", "value": 9}]},

    {"id": "RF11", "title": "Huyết áp rất cao kèm triệu chứng", "severity": "RED",
     "rationale": "Huyết áp tâm thu từ 180 kèm đau đầu, đau ngực hoặc khó thở",
     "all": [{"field": "systolic_bp", "op": ">=", "value": 180}],
     "any": [{"symptom": "chest_pain"}, {"symptom": "headache"}, {"symptom": "dyspnea"}]},

    {"id": "RF12", "title": "Dị ứng kèm khó thở hoặc sưng mặt", "severity": "RED",
     "rationale": "Nghi phản ứng dị ứng nặng",
     "all": [{"symptom": "allergic_reaction"}],
     "any": [{"symptom": "dyspnea"}, {"symptom": "swelling_face"}]},

    {"id": "RF13", "title": "Khó thở", "severity": "RED",
     "rationale": "Khó thở cần được đánh giá sớm, kể cả khi chưa đo được SpO2",
     "all": [{"symptom": "dyspnea"}]},

    {"id": "RF14", "title": "Ý nghĩ tự hại", "severity": "RED",
     "rationale": "Người bệnh nói có ý nghĩ tự hại, cần nhân viên y tế đánh giá ngay",
     "all": [{"symptom": "suicidal_ideation"}]}
  ]
}
$json$::jsonb, 'ACTIVE',
 (SELECT id FROM users WHERE email = 'admin@hc.vn'),
 (SELECT id FROM users WHERE email = 'admin@hc.vn'),
 now());

-- [MOI] Guard: moi ma symptom trong rule phai ton tai trong symptom_terms, neu khong migration that bai ngay.
DO $$
DECLARE missing TEXT;
BEGIN
  SELECT string_agg(DISTINCT j #>> '{}', ', ') INTO missing
  FROM red_flag_rule_sets rs,
       LATERAL jsonb_path_query(rs.content, '$.rules[*].**.symptom') j
  WHERE (j #>> '{}') NOT IN (SELECT code FROM symptom_terms);
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'Rule tham chieu ma trieu chung khong ton tai: %', missing;
  END IF;
END $$;
