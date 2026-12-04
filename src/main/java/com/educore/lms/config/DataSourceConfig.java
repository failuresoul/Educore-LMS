package com.educore.lms.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("prod")
public class DataSourceConfig {

    private static final int DEFAULT_POSTGRES_PORT = 5432;

    public record ParsedDatabaseUrl(String jdbcUrl, String username, String password) {
    }

    @Bean
    public DataSource dataSource(
            @Value("${spring.datasource.url:}") String springDatasourceUrl,
            @Value("${spring.datasource.username:}") String springDatasourceUsername,
            @Value("${spring.datasource.password:}") String springDatasourcePassword,
            @Value("${DATABASE_URL:}") String databaseUrl
    ) {
        if (springDatasourceUrl != null && !springDatasourceUrl.isBlank()) {
            return DataSourceBuilder.create()
                    .url(springDatasourceUrl.trim())
                    .username(springDatasourceUsername)
                    .password(springDatasourcePassword)
                    .build();
        }

        if (databaseUrl != null && !databaseUrl.isBlank()) {
            ParsedDatabaseUrl parsed = parseDatabaseUrl(databaseUrl);
            return DataSourceBuilder.create()
                    .url(parsed.jdbcUrl())
                    .username(parsed.username())
                    .password(parsed.password())
                    .build();
        }

        throw new IllegalStateException(
                "No database connection configured: set SPRING_DATASOURCE_URL or DATABASE_URL for prod profile"
        );
    }

    public static ParsedDatabaseUrl parseDatabaseUrl(String databaseUrl) {
        if (databaseUrl == null || databaseUrl.isBlank()) {
            throw new IllegalArgumentException("DATABASE_URL must not be blank");
        }

        URI uri = URI.create(databaseUrl.trim());
        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equalsIgnoreCase("postgres") && !scheme.equalsIgnoreCase("postgresql"))) {
            throw new IllegalArgumentException("Unsupported DATABASE_URL scheme: " + scheme);
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("DATABASE_URL is missing host");
        }

        String path = uri.getPath();
        if (path == null || path.length() <= 1) {
            throw new IllegalArgumentException("DATABASE_URL is missing database name");
        }

        String rawUserInfo = uri.getRawUserInfo();
        if (rawUserInfo == null || rawUserInfo.isBlank()) {
            throw new IllegalArgumentException("DATABASE_URL is missing username/password credentials");
        }

        int colonIndex = rawUserInfo.indexOf(':');
        String rawUsername = colonIndex >= 0 ? rawUserInfo.substring(0, colonIndex) : rawUserInfo;
        String rawPassword = colonIndex >= 0 ? rawUserInfo.substring(colonIndex + 1) : "";

        String username = URLDecoder.decode(rawUsername, StandardCharsets.UTF_8);
        String password = URLDecoder.decode(rawPassword, StandardCharsets.UTF_8);

        int port = uri.getPort() > 0 ? uri.getPort() : DEFAULT_POSTGRES_PORT;
        StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://")
                .append(host)
                .append(':')
                .append(port)
                .append(path);

        if (uri.getRawQuery() != null && !uri.getRawQuery().isBlank()) {
            jdbcUrl.append('?').append(uri.getRawQuery());
        }

        return new ParsedDatabaseUrl(jdbcUrl.toString(), username, password);
    }
}
