-- V7: tu dien trieu chung chuan (vocabulary) va cac cach noi khac (synonym).
-- Day la du lieu MAU cho do an, co the them/sua truc tiep trong bang symptom_terms, symptom_synonyms.

INSERT INTO symptom_terms (code, name_vi) VALUES
 ('chest_pain',            'đau ngực'),
 ('dyspnea',               'khó thở'),
 ('sweating',              'vã mồ hôi'),
 ('palpitations',          'hồi hộp'),
 ('fever',                 'sốt'),
 ('cough',                 'ho'),
 ('sore_throat',           'đau họng'),
 ('runny_nose',            'sổ mũi'),
 ('ear_pain',              'đau tai'),
 ('headache',              'đau đầu'),
 ('dizziness',             'chóng mặt'),
 ('abdominal_pain',        'đau bụng'),
 ('nausea_vomiting',       'buồn nôn'),
 ('diarrhea',              'tiêu chảy'),
 ('facial_droop',          'méo miệng'),
 ('speech_difficulty',     'nói khó'),
 ('limb_weakness',         'yếu tay chân'),
 ('loss_of_consciousness', 'ngất'),
 ('seizure',               'co giật'),
 ('severe_bleeding',       'chảy máu nhiều'),
 ('fracture_trauma',       'chấn thương'),
 ('allergic_reaction',     'dị ứng'),
 ('swelling_face',         'sưng mặt'),
 ('rash',                  'phát ban'),
 ('back_pain',             'đau lưng'),
 ('joint_pain',            'đau khớp'),
 -- [MOI] 3 term bi thieu so voi V5 cu / test set
 ('suicidal_ideation',     'ý nghĩ tự hại'),
 ('lump_wound',            'u cục'),
 ('fatigue_malaise',       'mệt mỏi');

INSERT INTO symptom_synonyms (term_id, synonym)
SELECT t.id, v.syn
FROM (VALUES
 ('chest_pain', 'đau tức ngực'), ('chest_pain', 'tức ngực'), ('chest_pain', 'đau thắt ngực'),
 ('chest_pain', 'nặng ngực'), ('chest_pain', 'đau tim'), ('chest_pain', 'đau ngực trái'),
 ('dyspnea', 'thở khó'), ('dyspnea', 'hụt hơi'), ('dyspnea', 'thở gấp'),
 ('dyspnea', 'thở không nổi'), ('dyspnea', 'ngạt thở'),
 ('sweating', 'đổ mồ hôi'), ('sweating', 'ra mồ hôi'), ('sweating', 'toát mồ hôi'),
 ('palpitations', 'đánh trống ngực'), ('palpitations', 'tim đập nhanh'), ('palpitations', 'tim đập mạnh'),
 ('fever', 'sốt nhẹ'), ('fever', 'sốt cao'), ('fever', 'phát sốt'), ('fever', 'nóng sốt'),
 ('cough', 'ho khan'), ('cough', 'ho có đờm'), ('cough', 'ho kéo dài'), ('cough', 'ho nhiều'),
 ('sore_throat', 'rát họng'), ('sore_throat', 'viêm họng'), ('sore_throat', 'nuốt đau'), ('sore_throat', 'ngứa họng'),
 ('runny_nose', 'chảy mũi'), ('runny_nose', 'nghẹt mũi'), ('runny_nose', 'ngạt mũi'),
 ('ear_pain', 'ù tai'), ('ear_pain', 'nhức tai'),
 ('headache', 'nhức đầu'), ('headache', 'đau nửa đầu'), ('headache', 'đau đầu dữ dội'),
 ('dizziness', 'hoa mắt'), ('dizziness', 'choáng váng'), ('dizziness', 'quay cuồng'),
 ('abdominal_pain', 'đau dạ dày'), ('abdominal_pain', 'đau thượng vị'),
 ('abdominal_pain', 'đau bụng dưới'), ('abdominal_pain', 'đau quặn bụng'),
 ('nausea_vomiting', 'nôn'), ('nausea_vomiting', 'ói'), ('nausea_vomiting', 'nôn ói'), ('nausea_vomiting', 'nôn mửa'),
 ('diarrhea', 'đi ngoài'), ('diarrhea', 'đi phân lỏng'), ('diarrhea', 'phân lỏng'),
 ('facial_droop', 'lệch miệng'), ('facial_droop', 'liệt mặt'), ('facial_droop', 'miệng méo'),
 ('speech_difficulty', 'nói ngọng'), ('speech_difficulty', 'nói líu lưỡi'), ('speech_difficulty', 'không nói được'),
 ('limb_weakness', 'yếu tay'), ('limb_weakness', 'yếu chân'), ('limb_weakness', 'liệt tay'),
 ('limb_weakness', 'liệt chân'), ('limb_weakness', 'liệt nửa người'), ('limb_weakness', 'tê yếu nửa người'),
 ('loss_of_consciousness', 'bất tỉnh'), ('loss_of_consciousness', 'ngất xỉu'),
 ('loss_of_consciousness', 'mất ý thức'), ('loss_of_consciousness', 'lịm đi'),
 ('seizure', 'động kinh'), ('seizure', 'lên cơn giật'), ('seizure', 'giật toàn thân'),
 ('severe_bleeding', 'mất máu'), ('severe_bleeding', 'xuất huyết'), ('severe_bleeding', 'chảy máu không cầm'),
 ('fracture_trauma', 'té ngã'), ('fracture_trauma', 'ngã'), ('fracture_trauma', 'gãy tay'),
 ('fracture_trauma', 'gãy chân'), ('fracture_trauma', 'tai nạn'), ('fracture_trauma', 'bong gân'),
 ('fracture_trauma', 'vết thương'),
 ('allergic_reaction', 'nổi mề đay'), ('allergic_reaction', 'mề đay'),
 ('allergic_reaction', 'sốc phản vệ'), ('allergic_reaction', 'phản ứng thuốc'),
 ('swelling_face', 'sưng môi'), ('swelling_face', 'phù mặt'), ('swelling_face', 'sưng lưỡi'),
 ('rash', 'nổi mẩn'), ('rash', 'mẩn ngứa'), ('rash', 'ngứa'), ('rash', 'nổi mụn nước'),
 ('back_pain', 'đau cột sống'), ('back_pain', 'đau thắt lưng'),
 ('joint_pain', 'sưng khớp'), ('joint_pain', 'đau đầu gối'), ('joint_pain', 'đau khớp gối'),
 ('dyspnea', 'tím môi'),
 ('suicidal_ideation', 'muốn tự tử'), ('suicidal_ideation', 'tự tử'), ('suicidal_ideation', 'tự làm hại'),
 ('suicidal_ideation', 'không muốn sống'), ('suicidal_ideation', 'muốn chết'),
 ('lump_wound', 'u cục'), ('lump_wound', 'khối u'), ('lump_wound', 'nổi hạch'),
 ('lump_wound', 'áp xe'), ('lump_wound', 'nhọt'), ('lump_wound', 'vết cắt'),
 ('fatigue_malaise', 'mệt mỏi'), ('fatigue_malaise', 'uể oải'),
 ('fatigue_malaise', 'khó chịu trong người')
) AS v(code, syn)
JOIN symptom_terms t ON t.code = v.code;

-- [MOI] Chinh ten chuan (name_vi) cung la mot cach noi: them vao synonym de matcher chi tra 1 bang.
INSERT INTO symptom_synonyms (term_id, synonym)
SELECT id, name_vi FROM symptom_terms
ON CONFLICT (term_id, synonym) DO NOTHING;
-- Them cum ngan cho fatigue_malaise ("vet thuong" da thuoc fracture_trauma, khong lap sang term khac):
INSERT INTO symptom_synonyms (term_id, synonym)
SELECT t.id, v.syn FROM (VALUES ('fatigue_malaise','mệt'), ('fatigue_malaise','khó chịu')) v(code, syn)
JOIN symptom_terms t ON t.code = v.code
ON CONFLICT (term_id, synonym) DO NOTHING;
