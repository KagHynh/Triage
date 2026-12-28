-- =====================================================
-- seed_3_data.sql : users, nhân viên, bệnh nhân, lịch bác sĩ, slot
-- Chạy SAU seed_1 (khoa) và seed_2 (phòng) của bạn.
-- Mật khẩu mọi tài khoản: 123456 (bcrypt qua pgcrypto, tương thích BCryptPasswordEncoder)
-- Dữ liệu bệnh nhân là GIẢ LẬP.
-- =====================================================
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. USERS ------------------------------------------------
INSERT INTO users (email, phone, pass_hash, role) VALUES
('admin@hc.vn',   '0900000001', crypt('123456', gen_salt('bf', 10)), 'ADMIN'),
('letan1@hc.vn',  '0900000002', crypt('123456', gen_salt('bf', 10)), 'RECEPTIONIST'),
('letan2@hc.vn',  '0900000003', crypt('123456', gen_salt('bf', 10)), 'RECEPTIONIST'),
('bs.cc1@hc.vn',  '0900000011', crypt('123456', gen_salt('bf', 10)), 'DOCTOR'),
('bs.noi1@hc.vn', '0900000012', crypt('123456', gen_salt('bf', 10)), 'DOCTOR'),
('bs.noi2@hc.vn', '0900000013', crypt('123456', gen_salt('bf', 10)), 'DOCTOR'),
('bs.noi3@hc.vn', '0900000014', crypt('123456', gen_salt('bf', 10)), 'DOCTOR'),
('bs.ngoai1@hc.vn','0900000015', crypt('123456', gen_salt('bf', 10)), 'DOCTOR'),
('bs.ngoai2@hc.vn','0900000016', crypt('123456', gen_salt('bf', 10)), 'DOCTOR'),
('bn1@mail.com',  '0910000001', crypt('123456', gen_salt('bf', 10)), 'PATIENT'),
('bn2@mail.com',  '0910000002', crypt('123456', gen_salt('bf', 10)), 'PATIENT'),
('bn3@mail.com',  '0910000003', crypt('123456', gen_salt('bf', 10)), 'PATIENT'),
('bn4@mail.com',  '0910000004', crypt('123456', gen_salt('bf', 10)), 'PATIENT'),
('bn5@mail.com',  '0910000005', crypt('123456', gen_salt('bf', 10)), 'PATIENT');

-- 2. EMPLOYEES -------------------------------------------
INSERT INTO employees (user_id, department_id, employee_type, full_name, title, bio)
SELECT u.id, NULL, 'RECEPTIONIST', v.full_name, 'Lễ tân', NULL
FROM (VALUES ('letan1@hc.vn','Nguyễn Thị Lan'), ('letan2@hc.vn','Trần Văn Hùng')) v(email, full_name)
JOIN users u ON u.email = v.email;

INSERT INTO employees (user_id, department_id, employee_type, full_name, title, bio)
SELECT u.id, d.id, 'DOCTOR', v.full_name, v.title, v.bio
FROM (VALUES
  ('bs.cc1@hc.vn',    'CC',    'BS. Lê Minh Quân',   'Bác sĩ CKI', 'Hồi sức cấp cứu'),
  ('bs.noi1@hc.vn',   'NOI',   'BS. Phạm Thu Hà',    'Bác sĩ CKI', 'Nội tổng quát'),
  ('bs.noi2@hc.vn',   'NOI',   'BS. Võ Đức Anh',     'Thạc sĩ',    'Nội tim mạch'),
  ('bs.noi3@hc.vn',   'NOI',   'BS. Đặng Thanh Tâm', 'Bác sĩ CKII','Nội hô hấp - tiêu hóa'),
  ('bs.ngoai1@hc.vn', 'NGOAI', 'BS. Hoàng Gia Bảo',  'Thạc sĩ',    'Ngoại chấn thương chỉnh hình'),
  ('bs.ngoai2@hc.vn', 'NGOAI', 'BS. Bùi Quang Vinh', 'Bác sĩ CKI', 'Ngoại tổng quát')
) v(email, dept_code, full_name, title, bio)
JOIN users u       ON u.email = v.email
JOIN departments d ON d.code  = v.dept_code;

-- 3. PATIENTS (giả lập) ----------------------------------
INSERT INTO patients (user_id, full_name, dob, gender, phone, email, address,
                      emergency_contact_name, emergency_contact_phone, is_synthetic)
SELECT u.id, v.full_name, v.dob::date, v.gender, u.phone, u.email, v.address,
       v.ec_name, v.ec_phone, TRUE
FROM (VALUES
  ('bn1@mail.com','Nguyễn Văn An', '1985-03-12','MALE',  'Quận 1, TP.HCM',     'Nguyễn Thị Hoa','0920000001'),
  ('bn2@mail.com','Trần Thị Bình', '1992-07-25','FEMALE','Biên Hòa, Đồng Nai', 'Trần Văn Cường','0920000002'),
  ('bn3@mail.com','Lê Quốc Cường', '1960-11-02','MALE',  'Thủ Đức, TP.HCM',    'Lê Thị Dung',   '0920000003'),
  ('bn4@mail.com','Phạm Gia Hân',  '2021-05-30','FEMALE','Tân Phú, Đồng Nai',  'Phạm Văn Hải',  '0920000004'),
  ('bn5@mail.com','Võ Thị Mai',    '1998-01-18','FEMALE','Dĩ An, Bình Dương',  'Võ Văn Nam',    '0920000005')
) v(email, full_name, dob, gender, address, ec_name, ec_phone)
JOIN users u ON u.email = v.email;

-- Bệnh nhân vãng lai (walk-in, chưa có tài khoản)
INSERT INTO patients (user_id, full_name, dob, gender, phone, address, is_synthetic) VALUES
(NULL, 'Đỗ Văn Khoa', '1975-09-09', 'MALE',   '0930000001', 'Long Thành, Đồng Nai', TRUE),
(NULL, 'Mai Thị Lụa', '1950-12-20', 'FEMALE', '0930000002', 'Trảng Bom, Đồng Nai',  TRUE);

-- 4. MEDICAL HISTORY (giả lập) ---------------------------
INSERT INTO medical_history (patient_id, type, description, recorded_on)
SELECT p.id, v.type, v.description, v.recorded_on::date
FROM (VALUES
  ('bn3@mail.com', 'CHRONIC_DISEASE',    'Tăng huyết áp độ 2',      '2020-05-01'),
  ('bn3@mail.com', 'CURRENT_MEDICATION', 'Amlodipine 5mg mỗi ngày', '2024-01-10'),
  ('bn1@mail.com', 'ALLERGY',            'Dị ứng Penicillin',        '2018-03-15'),
  ('bn5@mail.com', 'CHRONIC_DISEASE',    'Hen phế quản nhẹ',         '2015-08-20'),
  ('bn2@mail.com', 'SURGERY',            'Cắt ruột thừa năm 2019',   '2019-06-11')
) v(email, type, description, recorded_on)
JOIN users u    ON u.email = v.email
JOIN patients p ON p.user_id = u.id;

-- 5. DOCTOR SCHEDULES: 7 ngày tới (trừ Chủ nhật), sáng + chiều
--    Bác sĩ Cấp cứu trực cả ngày liên tục (07:00-19:00).
INSERT INTO doctor_schedules (doctor_id, room_id, work_date, start_time, end_time, slot_minutes)
SELECT e.id,
       (SELECT r.id FROM rooms r WHERE r.department_id = e.department_id ORDER BY r.code LIMIT 1),
       d::date, v.st::time, v.et::time, 30
FROM employees e
JOIN departments dep ON dep.id = e.department_id AND dep.code <> 'CC'
CROSS JOIN generate_series(CURRENT_DATE, CURRENT_DATE + 6, INTERVAL '1 day') d
CROSS JOIN (VALUES ('08:00','11:30'), ('13:30','17:00')) AS v(st, et)
WHERE e.employee_type = 'DOCTOR'
  AND EXTRACT(ISODOW FROM d) < 7;

INSERT INTO doctor_schedules (doctor_id, room_id, work_date, start_time, end_time, slot_minutes)
SELECT e.id,
       (SELECT r.id FROM rooms r WHERE r.department_id = e.department_id ORDER BY r.code LIMIT 1),
       d::date, '07:00', '19:00', 30
FROM employees e
JOIN departments dep ON dep.id = e.department_id AND dep.code = 'CC'
CROSS JOIN generate_series(CURRENT_DATE, CURRENT_DATE + 6, INTERVAL '1 day') d
WHERE e.employee_type = 'DOCTOR';

-- 6. TIME SLOTS sinh tự động ------------------------------
INSERT INTO time_slots (schedule_id, start_at, end_at)
SELECT s.id, g, g + (s.slot_minutes || ' minutes')::interval
FROM doctor_schedules s,
LATERAL generate_series(
    s.work_date + s.start_time,
    s.work_date + s.end_time - (s.slot_minutes || ' minutes')::interval,
    (s.slot_minutes || ' minutes')::interval
) AS g;

-- 7. Hai lịch hẹn mẫu (bn1, bn2 với bác sĩ khoa Nội) ------
WITH pick AS (
  SELECT ts.id AS slot_id, ds.doctor_id,
         row_number() OVER (ORDER BY ts.start_at) AS rn
  FROM time_slots ts
  JOIN doctor_schedules ds ON ds.id = ts.schedule_id
  JOIN employees e   ON e.id = ds.doctor_id
  JOIN departments d ON d.id = e.department_id AND d.code = 'NOI'
  WHERE ts.status = 'AVAILABLE' AND ts.start_at > now()
  ORDER BY ts.start_at
  LIMIT 2
), ins AS (
  INSERT INTO appointments (patient_id, doctor_id, slot_id, reason, status, created_by)
  SELECT (SELECT p.id FROM patients p JOIN users u ON u.id = p.user_id
          WHERE u.email = CASE pick.rn WHEN 1 THEN 'bn1@mail.com' ELSE 'bn2@mail.com' END),
         pick.doctor_id, pick.slot_id,
         CASE pick.rn WHEN 1 THEN 'Đau dạ dày 3 ngày' ELSE 'Khám tổng quát' END,
         'CONFIRMED',
         (SELECT id FROM users WHERE email = 'letan1@hc.vn')
  FROM pick
  RETURNING slot_id
)
UPDATE time_slots SET status = 'BOOKED' WHERE id IN (SELECT slot_id FROM ins);

-- 8. Counter hàng đợi hôm nay -----------------------------
INSERT INTO queue_counters (department_id, queue_date, last_number)
SELECT id, CURRENT_DATE, 0 FROM departments;
