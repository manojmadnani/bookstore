package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.bookstore.config.AdminSeeder;
import java.util.Locale;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;

class DatabaseSetupTest extends IntegrationTestBase {

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    DataSource dataSource;
    @Autowired
    Flyway flyway;
    @Autowired
    AdminSeeder adminSeeder;
    @Value("${app.admin.email}")
    String adminEmail;

    @Test
    void testsUseTheSeparateTestDatabase() {
        assertThat(jdbc.queryForObject("select current_database()", String.class)).isEqualTo("bookstore_test");
    }

    @Test
    void sampleDataIsLoaded() {
        assertThat(count("books")).isEqualTo(9);
        assertThat(count("brands")).isEqualTo(3);
        assertThat(count("categories")).isEqualTo(23);
        assertThat(count("book_categories")).isEqualTo(20);
        assertThat(jdbc.queryForObject("select count(*) from coupons where code = 'BOOK100'", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select price from books where isbn = '9780000000001'", java.math.BigDecimal.class))
                .isEqualByComparingTo("399.00");
    }

    @Test
    void runningTheSetupAgainCreatesNoDuplicates() {
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        adminSeeder.run(new DefaultApplicationArguments());
        adminSeeder.run(new DefaultApplicationArguments());

        assertThat(count("books")).isEqualTo(9);
        assertThat(count("categories")).isEqualTo(23);
        assertThat(jdbc.queryForObject("select count(*) from users where role = 'ADMIN' and email = ?",
                Integer.class, adminEmail.trim().toLowerCase(Locale.ROOT))).isEqualTo(1);
    }

    @Test
    void adminPasswordIsStoredAsHash() {
        String hash = jdbc.queryForObject("select password_hash from users where email = ?", String.class,
                adminEmail.trim().toLowerCase(Locale.ROOT));
        assertThat(hash).startsWith("$2");
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
