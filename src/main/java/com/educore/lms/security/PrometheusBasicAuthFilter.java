package com.educore.lms.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates Prometheus scraper Basic Auth requests on /actuator/prometheus and /actuator/metrics/**
 * using PROMETHEUS_USER and PROMETHEUS_PASSWORD environment variables, without interfering with JWT auth.
 */
@Component
public class PrometheusBasicAuthFilter extends OncePerRequestFilter {

    private static final String BASIC_PREFIX = "Basic ";

    private final String prometheusUser;
    private final String prometheusPassword;

    public PrometheusBasicAuthFilter(
            @Value("${PROMETHEUS_USER:}") String prometheusUser,
            @Value("${PROMETHEUS_PASSWORD:}") String prometheusPassword
    ) {
        this.prometheusUser = prometheusUser;
        this.prometheusPassword = prometheusPassword;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !(uri.equals("/actuator/prometheus")
                || uri.equals("/actuator/metrics")
                || uri.startsWith("/actuator/metrics/"));
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        if (prometheusUser != null && !prometheusUser.isBlank()
                && prometheusPassword != null && !prometheusPassword.isBlank()
                && SecurityContextHolder.getContext().getAuthentication() == null) {

            String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authHeader != null && authHeader.startsWith(BASIC_PREFIX)) {
                try {
                    String encoded = authHeader.substring(BASIC_PREFIX.length()).trim();
                    String decoded = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
                    int sep = decoded.indexOf(':');
                    if (sep > 0) {
                        String user = decoded.substring(0, sep);
                        String pass = decoded.substring(sep + 1);
                        if (constantTimeEquals(user, prometheusUser)
                                && constantTimeEquals(pass, prometheusPassword)) {
                            UsernamePasswordAuthenticationToken authentication =
                                    new UsernamePasswordAuthenticationToken(
                                            prometheusUser,
                                            null,
                                            List.of(new SimpleGrantedAuthority("ROLE_PROMETHEUS"))
                                    );
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                        }
                    }
                } catch (IllegalArgumentException ex) {
                    SecurityContextHolder.clearContext();
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
