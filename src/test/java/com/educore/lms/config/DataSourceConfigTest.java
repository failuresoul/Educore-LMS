package com.educore.lms.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DataSourceConfigTest {

    @Test
    void parseDatabaseUrl_standardRenderPostgresUrl_returnsJdbcUrlAndCredentials() {
        DataSourceConfig.ParsedDatabaseUrl parsed = DataSourceConfig.parseDatabaseUrl(
                "postgres://educore_user:secret123@dpg-abc123.oregon-postgres.render.com:5432/educore_lms"
        );

        assertThat(parsed.jdbcUrl())
                .isEqualTo("jdbc:postgresql://dpg-abc123.oregon-postgres.render.com:5432/educore_lms");
        assertThat(parsed.username()).isEqualTo("educore_user");
        assertThat(parsed.password()).isEqualTo("secret123");
    }

    @Test
    void parseDatabaseUrl_withoutPortWithQueryAndEncodedPassword_defaultsPortAndDecodesCredentials() {
        DataSourceConfig.ParsedDatabaseUrl parsed = DataSourceConfig.parseDatabaseUrl(
                "postgresql://admin:p%40ss%3Aword@dpg-xyz.render.com/educore_db?sslmode=require"
        );

        assertThat(parsed.jdbcUrl())
                .isEqualTo("jdbc:postgresql://dpg-xyz.render.com:5432/educore_db?sslmode=require");
        assertThat(parsed.username()).isEqualTo("admin");
        assertThat(parsed.password()).isEqualTo("p@ss:word");
    }

    @Test
    void parseDatabaseUrl_invalidOrUnsupportedUrl_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> DataSourceConfig.parseDatabaseUrl(""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DataSourceConfig.parseDatabaseUrl("mysql://user:pass@localhost:3306/db"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DataSourceConfig.parseDatabaseUrl("postgres://localhost:5432/db"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
