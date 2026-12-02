package tz.co.chambaka.glyt.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate {@code ddl-auto=update} never drops columns. After catalog pricing was removed,
 * live MySQL can still have NOT NULL {@code quotations.service_id}, which breaks bag-count quotes.
 * This runner drops obsolete catalog leftovers idempotently on startup.
 */
@Component
@Order(1)
public class CatalogSchemaCleanup implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogSchemaCleanup.class);

    private final JdbcTemplate jdbc;

    public CatalogSchemaCleanup(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        dropColumnIfPresent("quotations", "service_id");
        dropColumnIfPresent("bookings", "service_id");
        dropTableIfPresent("services");
        dropTableIfPresent("catalog_services");
    }

    private void dropColumnIfPresent(String table, String column) {
        if (!columnExists(table, column)) {
            return;
        }
        dropForeignKeysReferencing(table, column);
        jdbc.execute("ALTER TABLE `" + table + "` DROP COLUMN `" + column + "`");
        log.warn("Dropped obsolete column {}.{} (catalog pricing removed)", table, column);
    }

    private void dropTableIfPresent(String table) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = ?
                """,
                Integer.class,
                table
        );
        if (count == null || count == 0) {
            return;
        }
        jdbc.execute("DROP TABLE IF EXISTS `" + table + "`");
        log.warn("Dropped obsolete table {} (catalog pricing removed)", table);
    }

    private boolean columnExists(String table, String column) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
                """,
                Integer.class,
                table,
                column
        );
        return count != null && count > 0;
    }

    private void dropForeignKeysReferencing(String table, String column) {
        var keys = jdbc.queryForList(
                """
                SELECT CONSTRAINT_NAME AS name
                FROM information_schema.KEY_COLUMN_USAGE
                WHERE table_schema = DATABASE()
                  AND table_name = ?
                  AND column_name = ?
                  AND referenced_table_name IS NOT NULL
                """,
                table,
                column
        );
        for (var row : keys) {
            Object name = row.get("name");
            if (name == null || String.valueOf(name).isBlank()) {
                continue;
            }
            jdbc.execute("ALTER TABLE `" + table + "` DROP FOREIGN KEY `" + name + "`");
            log.warn("Dropped FK {}.{} before removing column {}", table, name, column);
        }
    }
}
