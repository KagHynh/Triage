-- V6: rang buoc cho luot kham (visits). V1 chua co CHECK cho cot status.

ALTER TABLE visits ADD CONSTRAINT ck_visits_status
    CHECK (status IN ('WAITING','IN_PROGRESS','COMPLETED','CANCELLED'));

-- Mot lich hen chi duoc check-in mot lan (tru khi luot kham do da bi huy)
CREATE UNIQUE INDEX ux_visits_active_appointment ON visits(appointment_id)
    WHERE appointment_id IS NOT NULL AND status <> 'CANCELLED';

-- Mot benh nhan chi co mot luot kham dang mo (dang cho hoac dang kham)
CREATE UNIQUE INDEX ux_visits_active_patient ON visits(patient_id)
    WHERE status IN ('WAITING','IN_PROGRESS');

-- [MOI] APPOINTMENT phai co appointment_id, WALK_IN thi khong
ALTER TABLE visits ADD CONSTRAINT ck_visits_arrival_appointment
    CHECK ((arrival_type = 'APPOINTMENT') = (appointment_id IS NOT NULL));
