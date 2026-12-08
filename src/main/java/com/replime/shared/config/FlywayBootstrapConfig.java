package com.replime.shared.config;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;

import javax.sql.DataSource;

@Configuration
public class FlywayBootstrapConfig {

    private static final String LATEST_LEGACY_MIGRATION = "8";

    @Bean
    FlywayMigrationStrategy flywayMigrationStrategy(DataSource dataSource) {
        return flyway -> {
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

            boolean hasSchemaHistory = Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                    """
                    SELECT EXISTS (
                        SELECT 1
                        FROM information_schema.tables
                        WHERE table_schema = current_schema()
                          AND table_name = 'flyway_schema_history'
                    )
                    """,
                    Boolean.class
            ));

            Integer applicationTableCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM information_schema.tables
                    WHERE table_schema = current_schema()
                      AND table_type = 'BASE TABLE'
                      AND table_name <> 'flyway_schema_history'
                    """,
                    Integer.class
            );

            if (!hasSchemaHistory && applicationTableCount != null && applicationTableCount == 0) {
                Flyway.configure()
                        .configuration(flyway.getConfiguration())
                        .baselineVersion(MigrationVersion.fromVersion(LATEST_LEGACY_MIGRATION))
                        .load()
                        .baseline();
            }

            flyway.migrate();
        };
    }
}
