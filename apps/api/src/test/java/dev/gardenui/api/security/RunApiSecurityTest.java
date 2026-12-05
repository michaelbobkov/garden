package dev.gardenui.api.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gardenui.api.support.AbstractApiTest;
import dev.gardenui.api.support.TestJwts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

/** A-S2 · threats E1 (BFLA), E2 (CSRF), T1 (injection), T2 (mass assignment), A01. */
class RunApiSecurityTest extends AbstractApiTest {

  private static final String DEPLOY_API = "{\"command\":\"deploy\",\"actions\":[\"api\"]}";

  @Test
  void viewerCannotStartOrReadRuns() throws Exception {
    mvc.perform(
            withCsrf(TestJwts.VIEWER, post("/api/v1/environments/local/runs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(DEPLOY_API))
        .andExpect(status().isForbidden());
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/runs"))).andExpect(status().isForbidden());
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/runs/2f1c1c3e-0000-4000-8000-000000000000")))
        .andExpect(status().isForbidden());
  }

  @Test
  void viewerCanRead() throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/project"))).andExpect(status().isOk());
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/local/actions")))
        .andExpect(status().isOk());
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/local/status")))
        .andExpect(status().isOk());
  }

  @Test
  void csrfTokenRequiredForRunCreation() throws Exception {
    mvc.perform(
            as(TestJwts.OPERATOR, post("/api/v1/environments/local/runs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(DEPLOY_API))
        .andExpect(status().isForbidden());
  }

  @Test
  void operatorCanStartRun() throws Exception {
    mvc.perform(
            withCsrf(TestJwts.OPERATOR, post("/api/v1/environments/gcp/runs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(DEPLOY_API))
        .andExpect(status().isAccepted())
        .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/api/v1/runs/")))
        .andExpect(jsonPath("$.requestedBy").value(TestJwts.OPERATOR))
        .andExpect(jsonPath("$.command").value("deploy"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"command\":\"deploy\",\"actions\":[\"--force\"]}",
        "{\"command\":\"deploy\",\"actions\":[\"a;rm -rf /\"]}",
        "{\"command\":\"deploy\",\"actions\":[\"$(id)\"]}",
        "{\"command\":\"deploy\",\"actions\":[]}",
        "{\"command\":\"exec\",\"actions\":[\"api\"]}",
        "{\"command\":\"deploy\",\"actions\":[\"api\"],\"flags\":[\"--yes\"]}",
        "{\"command\":\"deploy\"}",
        "not-json"
      })
  void hostileOrMalformedBodiesAre400(String body) throws Exception {
    mvc.perform(
            withCsrf(TestJwts.OPERATOR, post("/api/v1/environments/local/runs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isBadRequest());
  }

  @Test
  void validNameOfWrongKindIs422() throws Exception {
    mvc.perform(
            withCsrf(TestJwts.OPERATOR, post("/api/v1/environments/local/runs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"command\":\"deploy\",\"actions\":[\"api-smoke\"]}"))
        .andExpect(status().isUnprocessableContent());
  }

  @ParameterizedTest
  @ValueSource(strings = {"other", "prod", "LOCAL", "a.b", "secret-env"})
  void unknownOrNotAllowlistedEnvironmentIs404(String env) throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/" + env + "/actions")))
        .andExpect(status().isNotFound());
  }

  @Test
  void semicolonInPathIsRejectedByFirewall() throws Exception {
    mvc.perform(as(TestJwts.VIEWER, get("/api/v1/environments/a;b/actions")))
        .andExpect(status().isBadRequest());
  }

  @Test
  void runLimitParameterValidated() throws Exception {
    mvc.perform(as(TestJwts.OPERATOR, get("/api/v1/runs").param("limit", "0")))
        .andExpect(status().isBadRequest());
    mvc.perform(as(TestJwts.OPERATOR, get("/api/v1/runs").param("limit", "51")))
        .andExpect(status().isBadRequest());
    mvc.perform(as(TestJwts.OPERATOR, get("/api/v1/runs/not-a-uuid")))
        .andExpect(status().isBadRequest());
    mvc.perform(as(TestJwts.OPERATOR, get("/api/v1/runs/2f1c1c3e-0000-4000-8000-000000000000")))
        .andExpect(status().isNotFound());
  }
}
