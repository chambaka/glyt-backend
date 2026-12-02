package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogSchemaCleanupTest {

    @Mock
    JdbcTemplate jdbc;

    @Test
    void runIsNoOpWhenNothingObsoleteExists() throws Exception {
        when(jdbc.queryForObject(contains("information_schema.columns"), eq(Integer.class), anyString(), anyString()))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("information_schema.tables"), eq(Integer.class), anyString()))
                .thenReturn(0);

        new CatalogSchemaCleanup(jdbc).run();

        verify(jdbc, never()).execute(anyString());
    }

    @Test
    void dropsColumnsWithForeignKeysAndObsoleteTables() throws Exception {
        when(jdbc.queryForObject(contains("information_schema.columns"), eq(Integer.class), eq("quotations"), eq("service_id")))
                .thenReturn(1);
        when(jdbc.queryForObject(contains("information_schema.columns"), eq(Integer.class), eq("bookings"), eq("service_id")))
                .thenReturn(1);
        Map<String, Object> blankFk = new HashMap<>();
        blankFk.put("name", "  ");
        Map<String, Object> nullFk = new HashMap<>();
        nullFk.put("name", null);
        when(jdbc.queryForList(contains("KEY_COLUMN_USAGE"), eq("quotations"), eq("service_id")))
                .thenReturn(List.of(
                        Map.of("name", "FKhfuryu1tsxahtie82j019vme1"),
                        blankFk
                ));
        when(jdbc.queryForList(contains("KEY_COLUMN_USAGE"), eq("bookings"), eq("service_id")))
                .thenReturn(List.of(nullFk));
        when(jdbc.queryForObject(contains("information_schema.tables"), eq(Integer.class), eq("services")))
                .thenReturn(1);
        when(jdbc.queryForObject(contains("information_schema.tables"), eq(Integer.class), eq("catalog_services")))
                .thenReturn(null);

        new CatalogSchemaCleanup(jdbc).run();

        verify(jdbc).execute("ALTER TABLE `quotations` DROP FOREIGN KEY `FKhfuryu1tsxahtie82j019vme1`");
        verify(jdbc).execute("ALTER TABLE `quotations` DROP COLUMN `service_id`");
        verify(jdbc).execute("ALTER TABLE `bookings` DROP COLUMN `service_id`");
        verify(jdbc).execute("DROP TABLE IF EXISTS `services`");
        verify(jdbc, never()).execute("DROP TABLE IF EXISTS `catalog_services`");
        verify(jdbc, times(2)).execute(contains("DROP COLUMN"));
    }

    @Test
    void treatsNullColumnCountAsAbsent() throws Exception {
        when(jdbc.queryForObject(contains("information_schema.columns"), eq(Integer.class), anyString(), anyString()))
                .thenReturn(null);
        when(jdbc.queryForObject(contains("information_schema.tables"), eq(Integer.class), anyString()))
                .thenReturn(0);

        new CatalogSchemaCleanup(jdbc).run();

        verify(jdbc, never()).execute(anyString());
    }
}
