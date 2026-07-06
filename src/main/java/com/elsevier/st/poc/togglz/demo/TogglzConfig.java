package com.elsevier.st.poc.togglz.demo;

import java.util.UUID;

import javax.sql.DataSource;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.togglz.core.repository.StateRepository;
import org.togglz.core.repository.cache.CachingStateRepository;
import org.togglz.core.repository.jdbc.JDBCStateRepository;
import org.togglz.core.user.SimpleFeatureUser;
import org.togglz.core.user.UserProvider;

@Configuration
public class TogglzConfig {

    private static final Logger log = LoggerFactory.getLogger(TogglzConfig.class);

    /** Request attribute where the resolved togglz user name is stashed, so the controller can echo it. */
    public static final String TOGGLZ_USER_ATTRIBUTE = "togglz.user";

    /**
     * Feature state is persisted in PostgreSQL (togglz auto-creates its table on first use).
     * The JDBC repository is wrapped in a local in-memory cache: reads are served from memory
     * and re-fetched from the database once the TTL expires. In a cluster this means nodes
     * converge to the latest database value within one TTL — eventual consistency, which is
     * fine for feature flags.
     */
    @Bean
    public StateRepository stateRepository(
            DataSource dataSource,
            @Value("${demo.cache.ttl-millis:10000}") long cacheTtlMillis) {

        JDBCStateRepository jdbcRepository = JDBCStateRepository.newBuilder(dataSource)
                .tableName("togglz")
                .createTable(true)
                .build();

        log.info("Togglz state repository: JDBC (table 'togglz') wrapped in a local cache, TTL={} ms", cacheTtlMillis);
        return new CachingStateRepository(jdbcRepository, cacheTtlMillis);
    }

    /**
     * Identifies "who" the current request is, which the gradual-rollout strategy hashes to
     * decide if this user falls inside the enabled percentage. Resolution order:
     * ?user=<name> query param, X-User header, otherwise a random id per request.
     * A stable name (e.g. ?user=alice) always gets the same verdict for a given percentage —
     * that's the stickiness of togglz's gradual rollout.
     */
    @Bean
    public UserProvider userProvider() {
        return () -> {
            String name = null;
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                name = (String) request.getAttribute(TOGGLZ_USER_ATTRIBUTE);
                if (name == null) {
                    name = request.getParameter("user");
                }
                if (name == null || name.isBlank()) {
                    name = request.getHeader("X-User");
                }
                if (name == null || name.isBlank()) {
                    name = "anon-" + UUID.randomUUID().toString().substring(0, 8);
                }
                request.setAttribute(TOGGLZ_USER_ATTRIBUTE, name);
            } else {
                name = "system";
            }
            // second argument marks the user as feature admin: permissive on purpose for the demo console
            return new SimpleFeatureUser(name, true);
        };
    }
}
