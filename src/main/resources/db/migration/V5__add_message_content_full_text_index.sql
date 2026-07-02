DO $$
BEGIN
    IF to_regclass('message') IS NOT NULL THEN
        EXECUTE '
            CREATE INDEX IF NOT EXISTS idx_message_content_fts
            ON message
            USING GIN (to_tsvector(''simple'', coalesce(content, '''')))
        ';
    END IF;
END $$;
