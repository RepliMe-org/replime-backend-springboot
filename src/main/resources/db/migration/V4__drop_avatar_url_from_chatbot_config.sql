DO $$
BEGIN
    IF to_regclass('chatbot_config') IS NOT NULL THEN
        EXECUTE '
            ALTER TABLE chatbot_config
                DROP COLUMN IF EXISTS avatar_url
        ';
    END IF;
END $$;
