package dev.gardenui.api.contract;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gardenui.api.support.AbstractApiTest;
import dev.gardenui.api.support.TestJwts;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultMatcher;

/**
 * A-C1 · schema-first: every response produced by the controllers must validate against
 * contracts/openapi.yaml (the source of truth shared with the web client).
 */
class OpenApiContractTest extends AbstractApiTest {

  private static final String SPEC = resolveSpec();

  private static String resolveSpec() {
    Path p = Path.of("..", "..", "contracts", "openapi.yaml").toAbsolutePath().normalize();
    if (!Files.exists(p)) {
      throw new IllegalStateException("contract not found: " + p);
    }
    return p.toUri().toString();
  }

  private static ResultMatcher matchesContract() {
    return openApi().isValid(SPEC);
  }

  @Test
  void me() throws Exception {
    mvc.perform(as(TestJwts.OPERATOR, get("/api/v1/me")))
        .andExpect(status().isOk())
        .andExpect(matchesContract());
  }

  @Test
  void project() throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/project")))
        .andExpect(status().isOk())
        .andExpect(matchesContract());
  }

  @Test
  void actionsAndStatus() throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/local/actions")))
        .andExpect(status().isOk())
        .andExpect(matchesContract());
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/local/status")))
        .andExpect(status().isOk())
        .andExpect(matchesContract());
  }

  @Test
  void unknownEnvironmentProblem() throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/nope/status")))
        .andExpect(status().isNotFound())
        .andExpect(matchesContract());
  }

  @Test
  void runLifecycle() throws Exception {
    var location =
        mvc.perform(
                withCsrf(TestJwts.OPERATOR, post("/api/v1/environments/local/runs"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"command\":\"deploy\",\"actions\":[\"api\"]}"))
            .andExpect(status().isAccepted())
            .andExpect(matchesContract())
            .andReturn()
            .getResponse()
            .getHeader("Location");
    mvc.perform(as(TestJwts.OPERATOR, get(location)))
        .andExpect(status().isOk())
        .andExpect(matchesContract());
    mvc.perform(as(TestJwts.OPERATOR, get("/api/v1/runs").param("limit", "5")))
        .andExpect(status().isOk())
        .andExpect(matchesContract());
  }

  @Test
  void unauthenticatedProblem() throws Exception {
    mvc.perform(get("/api/v1/project").header("Accept", "application/json"))
        .andExpect(status().isUnauthorized());
  }
}
