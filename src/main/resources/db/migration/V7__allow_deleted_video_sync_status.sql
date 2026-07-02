DO $$
BEGIN
    IF to_regclass('video') IS NOT NULL THEN
        EXECUTE '
            ALTER TABLE video
                DROP CONSTRAINT IF EXISTS video_sync_status_check
        ';

        EXECUTE '
            ALTER TABLE video
                ADD CONSTRAINT video_sync_status_check
                CHECK (sync_status IN (''PROCESSING'', ''COMPLETED'', ''FAILED'', ''DEAD'', ''DELETED''))
        ';
    END IF;
END $$;
