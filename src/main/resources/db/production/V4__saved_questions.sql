CREATE TABLE IF NOT EXISTS saved_questions (
    id uuid PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    question_id uuid NOT NULL REFERENCES question_bank(id) ON DELETE CASCADE,
    notes varchar(4000) NOT NULL DEFAULT '',
    study_status varchar(20) NOT NULL DEFAULT 'TO_REVIEW' CHECK (study_status IN ('TO_REVIEW', 'REVIEWING', 'MASTERED')),
    version bigint NOT NULL DEFAULT 0,
    saved_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_saved_question_owner UNIQUE(user_id, question_id)
);
CREATE INDEX IF NOT EXISTS idx_saved_questions_user_updated ON saved_questions(user_id, updated_at);
