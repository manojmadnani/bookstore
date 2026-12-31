package com.bookworm.bookstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultActions;

@ExtendWith(OutputCaptureExtension.class)
class AuthControllerTest extends ApiTestBase {

    @Autowired
    JwtDecoder jwtDecoder;
    @Value("${app.jwt.secret}")
    String jwtSecret;

    private ResultActions register(String body) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions loginRequest(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    // ---------------------------------------------------------------- register

    @Test
    void registerCreatesACustomerWith100GiftPoints(CapturedOutput output) throws Exception {
        String password = "My-Secret-Pass-987";
        register(registerJson("Asha.Rao@Example.com", password))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.firstName").value("Asha"))
                .andExpect(jsonPath("$.email").value("asha.rao@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.giftPoints").value(100))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(password))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("$2"))));

        String hash = jdbc.queryForObject("select password_hash from users where email = ?", String.class,
                "asha.rao@example.com");
        assertThat(hash).startsWith("$2").isNotEqualTo(password).doesNotContain(password);
        // Nothing the server printed contains the password or the hash
        assertThat(output.getAll()).doesNotContain(password).doesNotContain(hash);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // role and gift points cannot be chosen: extra fields are rejected
            "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"role1@example.com\",\"password\":\"Password123\",\"role\":\"ADMIN\"}",
            "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"role2@example.com\",\"password\":\"Password123\",\"giftPoints\":5000}"})
    void nobodyCanRegisterAsAdminOrPickGiftPoints(String body) throws Exception {
        register(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        assertThat(jdbc.queryForObject("select count(*) from users where email like 'role%@example.com'",
                Integer.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"firstName\":\"\",\"lastName\":\"B\",\"email\":\"a@example.com\",\"password\":\"Password123\"}",
            "{\"firstName\":\"A\",\"lastName\":\"\",\"email\":\"a@example.com\",\"password\":\"Password123\"}",
            "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"not-an-email\",\"password\":\"Password123\"}",
            "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"a@example.com\",\"password\":\"short7!\"}",
            "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"a@example.com\"}",
            "{}"})
    void registerWithInvalidInputGives400(String body) throws Exception {
        register(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").isString())
                .andExpect(jsonPath("$.details[0].message").isString());
    }

    @Test
    void passwordLongerThan72CharactersGives400() throws Exception {
        register(registerJson("long@example.com", "a".repeat(73)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("password"));
    }

    @Test
    void duplicateEmailGives409EvenWithOtherLetterCase() throws Exception {
        register(registerJson("dup@example.com", PASSWORD)).andExpect(status().isCreated());

        register(registerJson("dup@example.com", PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
        register(registerJson("DUP@Example.com", PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
        assertThat(jdbc.queryForObject("select count(*) from users where email = 'dup@example.com'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void theAdminEmailCannotBeRegisteredAgain() throws Exception {
        register(registerJson(adminEmail, PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    // ---------------------------------------------------------------- login

    @Test
    void loginReturnsASignedTokenThatExpiresInOneHour(CapturedOutput output) throws Exception {
        register(registerJson("login@example.com", PASSWORD)).andExpect(status().isCreated());

        String body = loginRequest("login@example.com", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.user.email").value("login@example.com"))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.giftPoints").value(100))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(PASSWORD).doesNotContain("$2");

        String token = com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");
        Jwt jwt = jwtDecoder.decode(token);
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("CUSTOMER");
        assertThat(jwt.getId()).isNotBlank();
        assertThat(jwt.getClaims()).doesNotContainKeys("password", "passwordHash", "email");
        assertThat(output.getAll()).doesNotContain(PASSWORD).doesNotContain(token);
    }

    @Test
    void loginEmailIsNotCaseSensitive() throws Exception {
        register(registerJson("case@example.com", PASSWORD)).andExpect(status().isCreated());
        loginRequest("CASE@Example.com", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndUnknownEmailBothGive401() throws Exception {
        register(registerJson("wrong@example.com", PASSWORD)).andExpect(status().isCreated());

        loginRequest("wrong@example.com", "Not-The-Password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        loginRequest("nobody@example.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"email\":\"not-an-email\",\"password\":\"x\"}",
            "{\"email\":\"a@example.com\",\"password\":\"\"}",
            "{\"email\":\"a@example.com\"}",
            "{}"})
    void loginWithInvalidInputGives400(String body) throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").isString());
    }

    @Test
    void adminCanLoginWithTheSeededAccount() throws Exception {
        loginRequest(adminEmail, adminPassword)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
    }

    // ---------------------------------------------------------------- logout and bad tokens

    @Test
    void afterLogoutTheTokenDoesNotWorkAnyMore() throws Exception {
        String token = customerToken();

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/cart").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized());
        flush();
        // Only the token id and its expiry time are stored, never the token
        assertThat(jdbc.queryForObject("select count(*) from revoked_tokens", Integer.class)).isEqualTo(1);
    }

    @Test
    void loggingOutOneTokenDoesNotAffectAnotherTokenOfTheSameUser() throws Exception {
        register(registerJson("two@example.com", PASSWORD)).andExpect(status().isCreated());
        String first = login("two@example.com", PASSWORD);
        String second = login("two@example.com", PASSWORD);

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(first)))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(second)))
                .andExpect(status().isNoContent());
    }

    @Test
    void logoutWithoutTokenGives401() throws Exception {
        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void garbageTokenGives401() throws Exception {
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer("not.a.token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void expiredTokenGives401() throws Exception {
        Instant now = Instant.now();
        String token = sign(jwtSecret, now.minus(Duration.ofHours(2)), now.minusSeconds(5));

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void tokenSignedWithAnotherKeyGives401() throws Exception {
        Instant now = Instant.now();
        String token = sign("another-secret-another-secret-another-secret", now, now.plusSeconds(3600));

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aValidTokenSignedWithTheRightKeyIsAccepted() throws Exception {
        // Proves that the two tests above fail only because of the expiry and the key
        Instant now = Instant.now();
        String token = sign(jwtSecret, now, now.plusSeconds(3600));

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());
    }

    private String sign(String secret, Instant issuedAt, Instant expiresAt) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        JwtClaimsSet claims = JwtClaimsSet.builder().id(UUID.randomUUID().toString()).subject("1")
                .claim("role", "CUSTOMER").issuedAt(issuedAt).expiresAt(expiresAt).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
