-- =========================================================
-- LUYỆN LÀ ĐẬU — MVP SCHEMA (PostgreSQL 15+)
-- Core flow: upload CV -> match JD -> pick persona -> mock
-- interview (chat) -> get feedback. RAG uses pgvector.
-- =========================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS vector;

-- ---------------------------------------------------------
-- USERS
-- ---------------------------------------------------------
CREATE TABLE users (
                       id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                       email         VARCHAR(255) UNIQUE NOT NULL,
                       password_hash VARCHAR(255) NOT NULL,
                       full_name     VARCHAR(255),
                       created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
                       updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- PERSONAS (Strict Tech Lead, Friendly HR, Senior Engineer, PM)
-- Seed data, not user-editable in MVP.
-- ---------------------------------------------------------
CREATE TABLE personas (
                          id            SERIAL PRIMARY KEY,
                          code          VARCHAR(50) UNIQUE NOT NULL,   -- STRICT_TECH_LEAD | FRIENDLY_HR | SENIOR_ENGINEER | PM
                          name          VARCHAR(100) NOT NULL,
                          description   TEXT,
                          system_prompt TEXT NOT NULL,                 -- base persona instructions fed to the LLM
                          created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- CV DOCUMENTS
-- ---------------------------------------------------------
CREATE TABLE cv_documents (
                              id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                              user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                              file_name   VARCHAR(255),
                              file_url    VARCHAR(500),      -- storage path (S3 / local / Railway volume)
                              raw_text    TEXT NOT NULL,     -- extracted plain text (via parser)
                              uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- JOB DESCRIPTIONS (pasted/target JD)
-- ---------------------------------------------------------
CREATE TABLE job_descriptions (
                                  id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                  user_id      UUID REFERENCES users(id) ON DELETE CASCADE,
                                  title        VARCHAR(255),
                                  company_name VARCHAR(255),
                                  raw_text     TEXT NOT NULL,
                                  created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- CV <-> JD ANALYSIS RESULT
-- ---------------------------------------------------------
CREATE TABLE cv_analysis (
                             id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                             cv_id       UUID NOT NULL REFERENCES cv_documents(id) ON DELETE CASCADE,
                             jd_id       UUID REFERENCES job_descriptions(id) ON DELETE SET NULL,
                             match_score NUMERIC(5,2),      -- 0-100
                             strengths   TEXT,
                             gaps        TEXT,
                             suggestions TEXT,
                             created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- INTERVIEW SESSIONS (one mock interview run)
-- ---------------------------------------------------------
CREATE TABLE interview_sessions (
                                    id         UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                    user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                    persona_id INT NOT NULL REFERENCES personas(id),
                                    cv_id      UUID REFERENCES cv_documents(id) ON DELETE SET NULL,
                                    jd_id      UUID REFERENCES job_descriptions(id) ON DELETE SET NULL,
                                    status     VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS', -- IN_PROGRESS | COMPLETED | ABANDONED
                                    started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                    ended_at   TIMESTAMPTZ
);

-- ---------------------------------------------------------
-- SESSION MESSAGES (chat turns: candidate <-> persona)
-- ---------------------------------------------------------
CREATE TABLE session_messages (
                                  id         BIGSERIAL PRIMARY KEY,
                                  session_id UUID NOT NULL REFERENCES interview_sessions(id) ON DELETE CASCADE,
                                  sender     VARCHAR(10) NOT NULL,   -- USER | PERSONA
                                  content    TEXT NOT NULL,
                                  turn_index INT NOT NULL,
                                  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_session_messages_session ON session_messages(session_id, turn_index);

-- ---------------------------------------------------------
-- SESSION FEEDBACK (final evaluation after a session)
-- ---------------------------------------------------------
CREATE TABLE session_feedback (
                                  id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                  session_id      UUID UNIQUE NOT NULL REFERENCES interview_sessions(id) ON DELETE CASCADE,
                                  overall_score   NUMERIC(5,2),
                                  strengths       TEXT,
                                  weaknesses      TEXT,
                                  recommendations TEXT,
                                  created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------
-- RAG CHUNKS (retrieval corpus: sample Q&A, tech docs, etc.)
-- Adjust VECTOR(...) dimension to match your embedding model,
-- e.g. 768 (bge-small), 1024 (bge-m3), 1536 (OpenAI text-embedding-3-small)
-- ---------------------------------------------------------
CREATE TABLE rag_chunks (
                            id          BIGSERIAL PRIMARY KEY,
                            source_type VARCHAR(50),        -- INTERVIEW_QA | TECH_DOC | COMPANY_INFO
                            source_ref  VARCHAR(255),       -- filename / url / doc id
                            content     TEXT NOT NULL,
                            embedding   VECTOR(1024),
                            created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_rag_chunks_embedding ON rag_chunks
    USING ivfflat (embedding vector_cosine_ops) WITH (lists = 100);

-- ---------------------------------------------------------
-- SEED PERSONAS
-- ---------------------------------------------------------
INSERT INTO personas (code, name, description, system_prompt) VALUES
                                                                  ('STRICT_TECH_LEAD', 'Strict Tech Lead', 'Deep technical drilling, low tolerance for vague answers', 'You are a strict, no-nonsense tech lead...'),
                                                                  ('FRIENDLY_HR', 'Friendly HR', 'Behavioral and culture-fit questions, warm tone', 'You are a friendly HR interviewer...'),
                                                                  ('SENIOR_ENGINEER', 'Senior Engineer', 'Peer-level technical discussion, collaborative tone', 'You are a senior engineer conducting a peer interview...'),
                                                                  ('PM', 'Product Manager', 'Product thinking, prioritization, stakeholder scenarios', 'You are a product manager assessing product sense...');