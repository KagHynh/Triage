-- =====================================================
-- V5 (VIẾT LẠI): thay cho V5__ai.sql cũ.
-- V5 cũ lỗi vì CREATE lại department_routing_rules và triage_sessions đã có ở V2,
-- đồng thời tạo song song symptom_vocabulary / red_flag_rules trùng chức năng với
-- symptom_terms / red_flag_rule_sets (V2). File này CHỈ bổ sung cái V2 còn thiếu.
-- Dữ liệu (seed) nằm ở V7, V8, V9 để đúng thứ tự phụ thuộc.
-- =====================================================

-- (1) red_flag_rule_sets: version đã duyệt thì bất biến, chỉ 1 bản ACTIVE
ALTER TABLE red_flag_rule_sets
    ADD CONSTRAINT ck_rule_sets_approval
    CHECK (status = 'DRAFT' OR (approved_by IS NOT NULL AND approved_at IS NOT NULL));

CREATE UNIQUE INDEX ux_rule_sets_single_active
    ON red_flag_rule_sets ((TRUE)) WHERE status = 'ACTIVE';

CREATE FUNCTION trg_rule_set_immutable() RETURNS trigger AS $$
BEGIN
    IF OLD.status <> 'DRAFT'
       AND (NEW.content IS DISTINCT FROM OLD.content OR NEW.version <> OLD.version) THEN
        RAISE EXCEPTION 'Rule set v% đã duyệt: không được sửa content/version, hãy tạo version mới', OLD.version;
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_rule_sets_immutable
    BEFORE UPDATE ON red_flag_rule_sets
    FOR EACH ROW EXECUTE FUNCTION trg_rule_set_immutable();

-- (2) triage_sessions / triage_suggestions: thêm cột cần cho tái lập và đánh giá
ALTER TABLE triage_sessions    ADD COLUMN input_snapshot JSONB;   -- bản chụp symptom_report + vitals + tuổi lúc chạy

ALTER TABLE triage_suggestions DROP CONSTRAINT ck_triage_suggestions_route;
ALTER TABLE triage_suggestions ADD CONSTRAINT ck_triage_suggestions_route
    CHECK (urgency_route IN ('URGENT_REVIEW','NORMAL_ROUTING','NEED_MORE_INFO','NO_MATCH'));
ALTER TABLE triage_suggestions ADD COLUMN latency_ms     INT;
ALTER TABLE triage_suggestions ADD COLUMN low_confidence BOOLEAN NOT NULL DEFAULT FALSE;

-- (3) human_reviews: đã quyết định thì phải có người duyệt, thời điểm và khoa cuối
ALTER TABLE human_reviews ADD CONSTRAINT ck_human_reviews_decided CHECK (
    status = 'PENDING'
    OR (reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL AND final_department_id IS NOT NULL));

-- (4) Chỉ ghi queue/chuyển khoa khi có human review làm căn cứ
ALTER TABLE queue_tickets         ADD COLUMN human_review_id BIGINT REFERENCES human_reviews(id);
ALTER TABLE department_transfers  ADD COLUMN human_review_id BIGINT REFERENCES human_reviews(id);

-- (5) Bản đồ triệu chứng -> khoa (đổi tên từ department_routing_rules của V5 cũ, tránh trùng V2)
--     department_routing_rules (V2) giữ nguyên: văn bản hướng dẫn cho tool get_department_rules()
CREATE TABLE symptom_department_map (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    term_id       BIGINT   NOT NULL REFERENCES symptom_terms(id),
    department_id BIGINT   NOT NULL REFERENCES departments(id),
    weight        SMALLINT NOT NULL DEFAULT 1 CHECK (weight > 0),
    CONSTRAINT uq_symptom_department_map UNIQUE (term_id, department_id)
);

-- (6) Test set + kết quả đánh giá
CREATE TABLE triage_test_cases (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category                 VARCHAR(30)  NOT NULL,
    input_text               TEXT         NOT NULL,
    age                      SMALLINT     CHECK (age BETWEEN 0 AND 120),
    vitals                   JSONB,
    pain_score               SMALLINT     CHECK (pain_score BETWEEN 0 AND 10),
    expected_route           VARCHAR(20)  NOT NULL,
    expected_department_code VARCHAR(30)  REFERENCES departments(code),
    expected_rule_codes      TEXT[]       NOT NULL DEFAULT '{}',   -- một ca có thể kích hoạt nhiều rule
    note                     VARCHAR(300),
    is_expert_reviewed       BOOLEAN      NOT NULL DEFAULT FALSE,  -- đề yêu cầu người có chuyên môn kiểm tra
    CONSTRAINT ck_test_category CHECK (category IN ('NORMAL','RED_FLAG','MISSING_INFO','NO_MATCH','EDGE')),
    CONSTRAINT ck_test_route CHECK (expected_route IN ('URGENT_REVIEW','NORMAL_ROUTING','NEED_MORE_INFO','NO_MATCH')),
    CONSTRAINT ck_test_dept_route CHECK (
        (expected_route IN ('NEED_MORE_INFO','NO_MATCH')) = (expected_department_code IS NULL))
);

CREATE TABLE eval_runs (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rule_set_id    BIGINT       NOT NULL REFERENCES red_flag_rule_sets(id),
    model_name     VARCHAR(100),
    prompt_version VARCHAR(50),
    note           VARCHAR(300),
    started_at     TIMESTAMP(0) NOT NULL DEFAULT now(),
    finished_at    TIMESTAMP(0)
);

CREATE TABLE eval_results (
    id                        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id                    BIGINT NOT NULL REFERENCES eval_runs(id),
    case_id                   BIGINT NOT NULL REFERENCES triage_test_cases(id),
    predicted_route           VARCHAR(20),
    predicted_department_code VARCHAR(30),
    triggered_rule_codes      TEXT[] NOT NULL DEFAULT '{}',
    route_correct             BOOLEAN,
    department_correct        BOOLEAN,
    latency_ms                INT,
    error                     VARCHAR(1000),
    CONSTRAINT uq_eval_results UNIQUE (run_id, case_id)
);

-- (7) Index cho khóa ngoại (PostgreSQL không tự tạo)
CREATE INDEX idx_triage_sessions_visit      ON triage_sessions(visit_id);
CREATE INDEX idx_extracted_symptoms_session ON extracted_symptoms(session_id);
CREATE INDEX idx_triage_suggestions_session ON triage_suggestions(session_id);
CREATE INDEX idx_triage_suggestions_route   ON triage_suggestions(urgency_route, created_at);
CREATE INDEX idx_evidence_suggestion        ON evidence(suggestion_id);
CREATE INDEX idx_dept_routing_rules_dept    ON department_routing_rules(department_id);
CREATE INDEX idx_symptom_synonyms_lower     ON symptom_synonyms(lower(synonym));
CREATE INDEX idx_eval_results_case          ON eval_results(case_id);
