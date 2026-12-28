CREATE TABLE symptom_terms (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code      VARCHAR(50)  NOT NULL UNIQUE,
    name_vi   VARCHAR(150) NOT NULL,
    is_active BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE symptom_synonyms (
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    term_id BIGINT       NOT NULL REFERENCES symptom_terms(id),
    synonym VARCHAR(150) NOT NULL,
    CONSTRAINT uq_symptom_synonyms UNIQUE (term_id, synonym)
);

CREATE TABLE red_flag_rule_sets (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    version     INT          NOT NULL UNIQUE,
    content     JSONB        NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    created_by  BIGINT       REFERENCES users(id),
    approved_by BIGINT       REFERENCES users(id),
    approved_at TIMESTAMP(0),
    created_at  TIMESTAMP(0) NOT NULL DEFAULT now(),
    CONSTRAINT ck_rule_sets_status CHECK (status IN ('DRAFT','APPROVED','ACTIVE','RETIRED'))
);

CREATE TABLE department_routing_rules (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    department_id BIGINT        NOT NULL REFERENCES departments(id),
    rule_text     VARCHAR(1000) NOT NULL,
    is_active     BOOLEAN       NOT NULL DEFAULT TRUE
);

CREATE TABLE triage_sessions (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    visit_id    BIGINT       NOT NULL REFERENCES visits(id),
    rule_set_id BIGINT       REFERENCES red_flag_rule_sets(id),
    status      VARCHAR(30)  NOT NULL DEFAULT 'RUNNING',
    ask_count   INT          NOT NULL DEFAULT 0,
    started_by  BIGINT       NOT NULL REFERENCES users(id),
    created_at  TIMESTAMP(0) NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP(0) NOT NULL DEFAULT now(),
    CONSTRAINT ck_triage_sessions_status CHECK (status IN
        ('RUNNING','NEED_MORE_INFO','PENDING_REVIEW','CONFIRMED','OVERRIDDEN','FAILED'))
);

CREATE TABLE extracted_symptoms (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id BIGINT       NOT NULL REFERENCES triage_sessions(id),
    term_id    BIGINT       REFERENCES symptom_terms(id),
    raw_text   VARCHAR(300) NOT NULL,
    negated    BOOLEAN      NOT NULL DEFAULT FALSE,
    confidence NUMERIC(4,3),
    created_at TIMESTAMP(0) NOT NULL DEFAULT now()
);

CREATE TABLE triage_suggestions (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id    BIGINT       NOT NULL REFERENCES triage_sessions(id),
    urgency_route VARCHAR(20)  NOT NULL,
    explanation   TEXT,
    model_name    VARCHAR(100),
    created_at    TIMESTAMP(0) NOT NULL DEFAULT now(),
    CONSTRAINT ck_triage_suggestions_route CHECK (urgency_route IN ('URGENT_REVIEW','NORMAL_ROUTING'))
);

CREATE TABLE department_candidates (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    suggestion_id BIGINT       NOT NULL REFERENCES triage_suggestions(id),
    department_id BIGINT       NOT NULL REFERENCES departments(id),
    rank_no       INT          NOT NULL,
    score         NUMERIC(5,4),
    reason        VARCHAR(500),
    CONSTRAINT uq_dept_candidates UNIQUE (suggestion_id, rank_no)
);

CREATE TABLE evidence (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    suggestion_id BIGINT        NOT NULL REFERENCES triage_suggestions(id),
    type          VARCHAR(20)   NOT NULL,
    ref_code      VARCHAR(100),
    snippet       VARCHAR(1000) NOT NULL,
    created_at    TIMESTAMP(0)  NOT NULL DEFAULT now(),
    CONSTRAINT ck_evidence_type CHECK (type IN ('RULE','SYMPTOM','VITAL','KB_DOC'))
);

CREATE TABLE human_reviews (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    suggestion_id       BIGINT       NOT NULL UNIQUE REFERENCES triage_suggestions(id),
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    reviewer_id         BIGINT       REFERENCES users(id),
    final_department_id BIGINT       REFERENCES departments(id),
    override_reason     VARCHAR(500),
    reviewed_at         TIMESTAMP(0),
    created_at          TIMESTAMP(0) NOT NULL DEFAULT now(),
    CONSTRAINT ck_human_reviews_status CHECK (status IN ('PENDING','CONFIRMED','OVERRIDDEN')),
    CONSTRAINT ck_human_reviews_override CHECK (
        status <> 'OVERRIDDEN' OR (override_reason IS NOT NULL AND final_department_id IS NOT NULL))
);

CREATE TABLE agent_traces (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id  BIGINT       NOT NULL REFERENCES triage_sessions(id),
    step_no     INT          NOT NULL,
    node        VARCHAR(50)  NOT NULL,
    tool_name   VARCHAR(100),
    input_json  JSONB,
    output_json JSONB,
    latency_ms  INT,
    error       VARCHAR(1000),
    created_at  TIMESTAMP(0) NOT NULL DEFAULT now(),
    CONSTRAINT uq_agent_traces_step UNIQUE (session_id, step_no)
);