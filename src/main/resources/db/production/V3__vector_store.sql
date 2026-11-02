-- Extension installation is an operator action (the production database init script installs pgvector).
-- Non-vector test databases can still migrate the application schema.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'vector') THEN
        CREATE TABLE IF NOT EXISTS document_embeddings (
            id bigserial PRIMARY KEY,
            content text NOT NULL,
            metadata jsonb,
            embedding vector(384)
        );
        CREATE INDEX IF NOT EXISTS idx_doc_embeddings_hnsw ON document_embeddings USING hnsw (embedding vector_cosine_ops);
    END IF;
END
$$;
