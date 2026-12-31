package com.bookworm.bookstore;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * The "test" profile points every test at the bookstore_test database, never bookstore.
 * The clock is a {@link MutableClock}; it follows real time at the start of every test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestClockConfig.class)
public abstract class IntegrationTestBase {

    @Autowired
    MutableClock clock;

    @BeforeEach
    void useRealTime() {
        clock.reset();
    }
}
