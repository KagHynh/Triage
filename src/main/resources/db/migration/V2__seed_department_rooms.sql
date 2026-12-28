-- Khoa (Chỉ giữ lại 3 khoa: Cấp cứu, Khoa Nội, Khoa Ngoại)
INSERT INTO departments (code, name, description, is_emergency) VALUES
 ('CC',     'Cấp cứu',     'Tiếp nhận và xử trí các trường hợp khẩn cấp', TRUE),
 ('NOI',    'Khoa Nội',    'Khám và điều trị các bệnh nội khoa',          FALSE),
 ('NGOAI',  'Khoa Ngoại',  'Khám và điều trị các bệnh ngoại khoa',        FALSE);

-- Phòng khám tương ứng cho 3 khoa trên
INSERT INTO rooms (department_id, code, name, floor)
SELECT d.id, r.code, r.name, r.floor
FROM (VALUES
 ('CC',     'CC01',  'Phòng cấp cứu 1',     1),
 ('NOI',    'P101',  'Phòng khám Nội 1',    1),
 ('NOI',    'P102',  'Phòng khám Nội 2',    1),
 ('NGOAI',  'P201',  'Phòng khám Ngoại 1',  2),
 ('NGOAI',  'P202',  'Phòng khám Ngoại 2',  2)
) AS r(dept_code, code, name, floor)
JOIN departments d ON d.code = r.dept_code;