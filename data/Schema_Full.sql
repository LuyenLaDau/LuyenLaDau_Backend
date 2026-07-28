-- =========================================================
-- LUYỆN LÀ ĐẬU — FULL SCHEMA (PostgreSQL 15+)
-- Superset of schema_mvp.sql: adds auth/session mgmt,
-- question bank, skills taxonomy, companies, per-turn
-- scoring, CV versioning, RAG per-persona scoping, and
-- fine-tuning/training run tracking.
-- =========================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS vector;

-- ---------------------------------------------------------
-- USERS & AUTH
-- ---------------------------------------------------------
CREATE TABLE users (
                       id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                       email         VARCHAR(255) UNIQUE NOT NULL,
                       password_hash VARCHAR(255) NOT NULL,
                       full_name     VARCHAR(255),
                       role          VARCHAR(20) NOT NULL DEFAULT 'CANDIDATE', -- CANDIDATE | ADMIN
                       avatar_url    VARCHAR(500),
                       is_active     BOOLEAN NOT NULL DEFAULT true,
                       created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
                       updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE refresh_tokens (
                                id         UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                token_hash VARCHAR(255) NOT NULL,
                                expires_at TIMESTAMPTZ NOT NULL,
                                revoked    BOOLEAN NOT NULL DEFAULT false,
                                created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- PERSONAS (versioned system prompts)
-- ---------------------------------------------------------
CREATE TABLE personas (
                          id            SERIAL PRIMARY KEY,
                          code          VARCHAR(50) UNIQUE NOT NULL,
                          name          VARCHAR(100) NOT NULL,
                          description   TEXT,
                          avatar_url    VARCHAR(500),
                          is_active     BOOLEAN NOT NULL DEFAULT true,
                          created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE persona_prompt_versions (
                                         id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                         persona_id    INT NOT NULL REFERENCES personas(id) ON DELETE CASCADE,
                                         version       INT NOT NULL,
                                         system_prompt TEXT NOT NULL,
                                         is_current    BOOLEAN NOT NULL DEFAULT false,
                                         created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
                                         UNIQUE (persona_id, version)
);

-- ---------------------------------------------------------
-- COMPANIES & TARGET ROLES (used for tailoring questions)
-- ---------------------------------------------------------
CREATE TABLE companies (
                           id         UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                           name       VARCHAR(255) NOT NULL,
                           industry   VARCHAR(100),
                           notes      TEXT,
                           created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE target_roles (
                              id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                              title        VARCHAR(255) NOT NULL,      -- e.g. "Fresher Java Backend Developer"
                              level        VARCHAR(50),                -- FRESHER | JUNIOR | MID | SENIOR
                              description  TEXT,
                              created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- SKILLS TAXONOMY
-- ---------------------------------------------------------
CREATE TABLE skills (
                        id   SERIAL PRIMARY KEY,
                        name VARCHAR(100) UNIQUE NOT NULL,   -- e.g. "Spring Boot", "Kafka", "Redis"
                        category VARCHAR(50)                 -- LANGUAGE | FRAMEWORK | DB | DEVOPS | SOFT_SKILL
);

CREATE TABLE user_skills (
                             user_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                             skill_id INT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
                             proficiency SMALLINT CHECK (proficiency BETWEEN 1 AND 5),
                             PRIMARY KEY (user_id, skill_id)
);

-- ---------------------------------------------------------
-- CV DOCUMENTS (versioned: e.g. EN/VN reformats)
-- ---------------------------------------------------------
CREATE TABLE cv_documents (
                              id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                              user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                              file_name    VARCHAR(255),
                              file_url     VARCHAR(500),
                              raw_text     TEXT NOT NULL,
                              language     VARCHAR(10) DEFAULT 'en',   -- en | vi
                              version      INT NOT NULL DEFAULT 1,
                              parent_cv_id UUID REFERENCES cv_documents(id) ON DELETE SET NULL, -- links reformatted versions
                              uploaded_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE cv_skills (
                           cv_id    UUID NOT NULL REFERENCES cv_documents(id) ON DELETE CASCADE,
                           skill_id INT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
                           PRIMARY KEY (cv_id, skill_id)
);

-- ---------------------------------------------------------
-- JOB DESCRIPTIONS
-- ---------------------------------------------------------
CREATE TABLE job_descriptions (
                                  id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                  user_id      UUID REFERENCES users(id) ON DELETE CASCADE,
                                  company_id   UUID REFERENCES companies(id) ON DELETE SET NULL,
                                  target_role_id UUID REFERENCES target_roles(id) ON DELETE SET NULL,
                                  title        VARCHAR(255),
                                  raw_text     TEXT NOT NULL,
                                  created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- CV <-> JD ANALYSIS
-- ---------------------------------------------------------
CREATE TABLE cv_analysis (
                             id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                             cv_id       UUID NOT NULL REFERENCES cv_documents(id) ON DELETE CASCADE,
                             jd_id       UUID REFERENCES job_descriptions(id) ON DELETE SET NULL,
                             match_score NUMERIC(5,2),
                             strengths   TEXT,
                             gaps        TEXT,
                             suggestions TEXT,
                             created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- QUESTION BANK (curated / RAG-sourced questions, reusable
-- across sessions; also seeds rag_chunks)
-- ---------------------------------------------------------
CREATE TABLE question_bank (
                               id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                               persona_id   INT REFERENCES personas(id) ON DELETE SET NULL, -- NULL = generic
                               topic        VARCHAR(100),         -- e.g. "System Design", "Java Core", "Behavioral"
                               difficulty   VARCHAR(20),          -- EASY | MEDIUM | HARD
                               content      TEXT NOT NULL,
                               sample_answer TEXT,
                               created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE question_tags (
                               question_id UUID NOT NULL REFERENCES question_bank(id) ON DELETE CASCADE,
                               tag         VARCHAR(50) NOT NULL,
                               PRIMARY KEY (question_id, tag)
);

-- ---------------------------------------------------------
-- INTERVIEW SESSIONS
-- ---------------------------------------------------------
CREATE TABLE interview_sessions (
                                    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                    persona_id      INT NOT NULL REFERENCES personas(id),
                                    cv_id           UUID REFERENCES cv_documents(id) ON DELETE SET NULL,
                                    jd_id           UUID REFERENCES job_descriptions(id) ON DELETE SET NULL,
                                    mode            VARCHAR(10) NOT NULL DEFAULT 'TEXT', -- TEXT | VOICE
                                    status          VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS', -- IN_PROGRESS | COMPLETED | ABANDONED
                                    duration_seconds INT,
                                    started_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
                                    ended_at        TIMESTAMPTZ
);

-- ---------------------------------------------------------
-- SESSION MESSAGES (+ optional voice transcript link)
-- ---------------------------------------------------------
CREATE TABLE session_messages (
                                  id         BIGSERIAL PRIMARY KEY,
                                  session_id UUID NOT NULL REFERENCES interview_sessions(id) ON DELETE CASCADE,
                                  question_id UUID REFERENCES question_bank(id) ON DELETE SET NULL, -- if sourced from bank
                                  sender     VARCHAR(10) NOT NULL,   -- USER | PERSONA
                                  content    TEXT NOT NULL,
                                  turn_index INT NOT NULL,
                                  audio_url  VARCHAR(500),           -- if voice mode
                                  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_session_messages_session ON session_messages(session_id, turn_index);

-- Per-turn scoring (fine-grained, in addition to overall feedback)
CREATE TABLE message_scores (
                                id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                message_id   BIGINT NOT NULL REFERENCES session_messages(id) ON DELETE CASCADE,
                                correctness  NUMERIC(5,2),
                                clarity      NUMERIC(5,2),
                                confidence   NUMERIC(5,2),
                                notes        TEXT,
                                created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- SESSION FEEDBACK
-- ---------------------------------------------------------
CREATE TABLE session_feedback (
                                  id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                  session_id      UUID UNIQUE NOT NULL REFERENCES interview_sessions(id) ON DELETE CASCADE,
                                  overall_score   NUMERIC(5,2),
                                  technical_score NUMERIC(5,2),
                                  communication_score NUMERIC(5,2),
                                  strengths       TEXT,
                                  weaknesses      TEXT,
                                  recommendations TEXT,
                                  created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- USER PROGRESS (aggregated analytics over time)
-- ---------------------------------------------------------
CREATE TABLE user_progress_stats (
                                     id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                     user_id           UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                     persona_id        INT REFERENCES personas(id) ON DELETE SET NULL,
                                     sessions_completed INT NOT NULL DEFAULT 0,
                                     avg_score         NUMERIC(5,2),
                                     last_session_at   TIMESTAMPTZ,
                                     updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
                                     UNIQUE (user_id, persona_id)
);

-- ---------------------------------------------------------
-- RAG CHUNKS (retrieval corpus; scoped by persona/topic)
-- Adjust VECTOR(...) dimension to match your embedding model.
-- ---------------------------------------------------------
CREATE TABLE rag_chunks (
                            id          BIGSERIAL PRIMARY KEY,
                            persona_id  INT REFERENCES personas(id) ON DELETE SET NULL, -- NULL = shared knowledge
                            source_type VARCHAR(50),        -- INTERVIEW_QA | TECH_DOC | COMPANY_INFO | CV_SAMPLE
                            source_ref  VARCHAR(255),
                            content     TEXT NOT NULL,
                            embedding   VECTOR(1024),
                            created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_rag_chunks_embedding ON rag_chunks
    USING ivfflat (embedding vector_cosine_ops) WITH (lists = 100);

-- ---------------------------------------------------------
-- FINE-TUNING / TRAINING RUN TRACKING (metadata only —
-- actual training happens on Colab; this just logs runs)
-- ---------------------------------------------------------
CREATE TABLE fine_tuning_datasets (
                                      id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                      name         VARCHAR(255) NOT NULL,
                                      description  TEXT,
                                      record_count INT,
                                      storage_url  VARCHAR(500),      -- where the jsonl/parquet lives
                                      created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE training_runs (
                               id             UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                               dataset_id     UUID REFERENCES fine_tuning_datasets(id) ON DELETE SET NULL,
                               base_model     VARCHAR(100) NOT NULL DEFAULT 'llama-3.2-3b',
                               method         VARCHAR(50) NOT NULL DEFAULT 'unsloth-lora',
                               hyperparams    JSONB,
                               status         VARCHAR(20) NOT NULL DEFAULT 'PENDING', -- PENDING | RUNNING | DONE | FAILED
                               output_model_url VARCHAR(500),
                               started_at     TIMESTAMPTZ,
                               finished_at    TIMESTAMPTZ,
                               created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- NOTIFICATIONS (optional — reminders to practice, etc.)
-- ---------------------------------------------------------
CREATE TABLE notifications (
                               id         UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                               user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                               type       VARCHAR(50),
                               content    TEXT,
                               is_read    BOOLEAN NOT NULL DEFAULT false,
                               created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- SEED PERSONAS + INITIAL PROMPT VERSION
-- ---------------------------------------------------------
INSERT INTO personas (code, name, description) VALUES
                                                   ('STRICT_TECH_LEAD', 'Strict Tech Lead', 'Deep technical drilling, low tolerance for vague answers'),
                                                   ('FRIENDLY_HR', 'Friendly HR', 'Behavioral and culture-fit questions, warm tone'),
                                                   ('SENIOR_ENGINEER', 'Senior Engineer', 'Peer-level technical discussion, collaborative tone'),
                                                   ('PM', 'Product Manager', 'Product thinking, prioritization, stakeholder scenarios');

INSERT INTO persona_prompt_versions (persona_id, version, system_prompt, is_current)
SELECT id, 1, 'You are a ' || name || ' conducting a mock interview...', true
FROM personas;