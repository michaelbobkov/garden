package dev.gardenui.api.security;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gardenui.api.support.AbstractApiTest;
import dev.gardenui.api.support.TestJwts;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** A-S1 · threats S1, E1, A02 (headers). */
class SecurityIapTest extends AbstractApiTest {

  @Test
  void missingTokenIs401ProblemJson() throws Exception {
    mvc.perform(get("/api/v1/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.status").value(401));
  }

  @Test
  void bearerHeaderIsIgnoredOnlyIapHeaderCounts() throws Exception {
    mvc.perform(
            get("/api/v1/me").header("Authorization", "Bearer " + TestJwts.token(TestJwts.VIEWER)))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void forgedOrExpiredTokenIs401() throws Exception {
    mvc.perform(
            get("/api/v1/me").header(IAP_HEADER, TestJwts.tokenSignedByOtherKey(TestJwts.VIEWER)))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            get("/api/v1/me")
                .header(
                    IAP_HEADER,
                    TestJwts.token(
                        TestJwts.ISSUER,
                        TestJwts.AUDIENCE,
                        TestJwts.VIEWER,
                        Instant.now().minusSeconds(600))))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/me").header(IAP_HEADER, "garbage"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void viewerRoleMapping() throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.principal").value(TestJwts.VIEWER))
        .andExpect(jsonPath("$.roles", contains("VIEWER")));
  }

  @Test
  void operatorRoleMappingIsCaseInsensitive() throws Exception {
    mvc.perform(as("Operator@Example.com", get("/api/v1/me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.roles", containsInAnyOrder("VIEWER", "OPERATOR")));
  }

  @Test
  void securityHeadersAndCsrfCookie() throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/me")))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(
            header()
                .string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
        .andExpect(header().string("Referrer-Policy", "no-referrer"))
        .andExpect(header().exists("X-Request-Id"))
        .andExpect(
            header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
        .andExpect(cookie().exists("XSRF-TOKEN"))
        .andExpect(cookie().sameSite("XSRF-TOKEN", "Strict"))
        .andExpect(cookie().httpOnly("XSRF-TOKEN", false));
  }

  @Test
  void unmappedRoutesAreDenied() throws Exception {
    mvc.perform(as(TestJwts.OPERATOR, get("/api/v1/debug"))).andExpect(status().is4xxClientError());
    mvc.perform(as(TestJwts.OPERATOR, get("/actuator/env"))).andExpect(status().is4xxClientError());
  }
}
