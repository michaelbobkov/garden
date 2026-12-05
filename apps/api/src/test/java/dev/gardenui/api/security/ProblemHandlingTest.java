package dev.gardenui.api.security;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gardenui.api.domain.error.GardenCommandException;
import dev.gardenui.api.domain.error.GardenTimeoutException;
import dev.gardenui.api.domain.error.GardenUnavailableException;
import dev.gardenui.api.support.AbstractApiTest;
import dev.gardenui.api.support.TestJwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A-S3 · threats I1 and A10 (exceptional conditions fail closed, no leaks). */
class ProblemHandlingTest extends AbstractApiTest {

  @AfterEach
  void reset() {
    STUB.failure = null;
  }

  @Test
  void gardenFailureIs502WithoutInternals() throws Exception {
    STUB.failure =
        new GardenCommandException(
            "configuration", "/home/runner/secret/garden.yml:2 at garden.mjs");
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/gcp/status")))
        .andExpect(status().isBadGateway())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.traceId").isNotEmpty())
        .andExpect(content().string(not(containsString("/home/runner"))))
        .andExpect(content().string(not(containsString("garden.mjs"))))
        .andExpect(content().string(not(containsString("Exception"))));
  }

  @Test
  void busyIs503AndTimeoutIs504() throws Exception {
    STUB.failure = new GardenUnavailableException();
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/gcp/actions")))
        .andExpect(status().isServiceUnavailable());
    STUB.failure = new GardenTimeoutException();
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/gcp/actions")))
        .andExpect(status().isGatewayTimeout());
  }

  @Test
  void unexpectedErrorIs500Generic() throws Exception {
    STUB.failure = new IllegalStateException("db password is hunter2");
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/gcp/actions")))
        .andExpect(status().isInternalServerError())
        .andExpect(content().string(not(containsString("hunter2"))));
  }
}
