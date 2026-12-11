package com.krillion.support;

import com.krillion.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;

/**
 * Base for tests against a real PostgreSQL (Testcontainers). Every test starts with empty game
 * tables and the clock at {@link #START}. The dev seeder is off so tests build their own data.
 */
@SpringBootTest(properties = {
        "krillion.dev-seed=false", "krillion.search.source=local", "krillion.schedule.enabled=false"})
@Import({TestcontainersConfiguration.class, IntegrationTestBase.ClockConfig.class})
public abstract class IntegrationTestBase {

    /** Midday, so moving the clock by minutes never changes the game day by accident. */
    protected static final Instant START = Instant.parse("2026-06-01T12:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(START);
        }
    }

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected JdbcTemplate jdbc;

    @BeforeEach
    void resetDatabaseAndClock() {
        jdbc.execute("""
                TRUNCATE guess, question_attempt, answer_stat, daily_set_question, daily_set,
                         question_valid_answer, question, player, app_user
                RESTART IDENTITY CASCADE
                """);
        clock.set(START);
    }
}
