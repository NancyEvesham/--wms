package com.medical.inventory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Auto-migration: on each startup, checks schema_version and applies pending DDL.
 * Add new Migration entries here when future versions need column renames,
 * type changes, or data migrations that Hibernate's ddl-auto=update can't handle.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MigrationRunner implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    public MigrationRunner(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final List<Migration> MIGRATIONS = List.of(
        // Future migrations go here, e.g.:
        // new Migration(2, "Rename stock to quantity",
        //     "ALTER TABLE medical_item ALTER COLUMN stock RENAME TO quantity")
        // new Migration(3, "Add supplier table",
        //     "CREATE TABLE IF NOT EXISTS supplier (id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(200))")
    );

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS schema_version (
                version INT PRIMARY KEY,
                description VARCHAR(500),
                applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """);

        int currentVersion = 0;
        try {
            var rs = jdbc.queryForList("SELECT MAX(version) AS v FROM schema_version");
            Object v = rs.isEmpty() || rs.get(0).get("v") == null ? 0 : rs.get(0).get("v");
            currentVersion = ((Number) v).intValue();
        } catch (Exception ignored) {
        }

        if (currentVersion == 0) {
            currentVersion = 1;
            jdbc.update("INSERT INTO schema_version (version, description) VALUES (?, ?)",
                currentVersion, "Base schema (Hibernate ddl-auto)");
            System.out.println("[Migration] Initialized schema version: v" + currentVersion);
        }

        for (Migration m : MIGRATIONS) {
            if (m.version > currentVersion) {
                System.out.println("[Migration] Applying v" + m.version + ": " + m.description);
                jdbc.execute(m.sql);
                jdbc.update("INSERT INTO schema_version (version, description) VALUES (?, ?)",
                    m.version, m.description);
                System.out.println("[Migration] v" + m.version + " done");
            }
        }

        String dataPath = "C:/medical-inventory-data/";
        System.out.println("[Migration] Data path: " + dataPath);
    }

    record Migration(int version, String description, String sql) {}
}
