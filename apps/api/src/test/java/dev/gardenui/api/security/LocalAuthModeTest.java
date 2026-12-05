package dev.gardenui.api.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gardenui.api.domain.port.GardenGateway;
import dev.gardenui.api.support.StubGardenGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * A-S9 · local development mode ({@code APP_AUTH_MODE=none}, only with {@code
 * APP_ENVIRONMENT=local}): a fixed local principal with both roles, so the UI works without IAP.
 * Found by the real-CLI container smoke test: {@code /me} must not fail for this principal.
 */
@SpringBootTest(properties = {"app.environment=local", "app.auth-mode=none"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LocalAuthModeTest {

  private static final StubGardenGateway STUB = new StubGardenGateway();

  @TestBean(name = "gardenGateway")
  GardenGateway gardenGateway;

  @Autowired MockMvc mvc;

  static GardenGateway gardenGateway() {
    return STUB;
  }

  @Test
  void meReturnsTheLocalDeveloperWithBothRoles() throws Exception {
    mvc.perform(get("/api/v1/me"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.principal").value("local-developer"))
        .andExpect(jsonPath("$.roles[0]").value("VIEWER"))
        .andExpect(jsonPath("$.roles[1]").value("OPERATOR"));
  }

  @Test
  void operatorEndpointsAreReachable() throws Exception {
    mvc.perform(get("/api/v1/runs")).andExpect(status().isOk());
  }
}
