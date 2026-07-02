DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'chatbot_config'
          AND column_name = 'ai_generated_description'
    ) THEN
        EXECUTE '
            ALTER TABLE chatbot_config
                ALTER COLUMN ai_generated_description TYPE TEXT
        ';
    END IF;
END $$;
