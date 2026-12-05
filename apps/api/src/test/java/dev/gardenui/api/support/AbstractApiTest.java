package dev.gardenui.api.support;

import dev.gardenui.api.config.IapJwtValidators;
import dev.gardenui.api.domain.port.GardenGateway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Full application context with the Garden gateway replaced by an in-memory stub and the IAP JWKS
 * replaced by a test public key. All validators are the production ones.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractApiTest {

  public static final String IAP_HEADER = "x-goog-iap-jwt-assertion";

  protected static final StubGardenGateway STUB = new StubGardenGateway();

  @TestBean(name = "gardenGateway")
  protected GardenGateway gardenGateway;

  @TestBean(name = "iapJwtDecoder")
  protected JwtDecoder iapJwtDecoder;

  @Autowired protected MockMvc mvc;

  static GardenGateway gardenGateway() {
    return STUB;
  }

  static JwtDecoder iapJwtDecoder() {
    return TestJwts.decoder(
        IapJwtValidators.create(TestJwts.ISSUER, null, TestJwts.PROJECT_NUMBER));
  }

  /**
   * Real SPA CSRF flow (ADR-0006): fetch the XSRF-TOKEN cookie with a GET, then echo it in the
   * X-XSRF-TOKEN header. Deliberately not using spring-security-test's csrf() shortcut.
   */
  protected MockHttpServletRequestBuilder withCsrf(String email, MockHttpServletRequestBuilder b)
      throws Exception {
    var cookie =
        mvc.perform(
                as(
                    email,
                    org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/api/v1/me")))
            .andReturn()
            .getResponse()
            .getCookie("XSRF-TOKEN");
    if (cookie == null) {
      throw new IllegalStateException("no XSRF-TOKEN cookie issued");
    }
    return as(email, b).cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
  }

  protected static MockHttpServletRequestBuilder as(String email, MockHttpServletRequestBuilder b) {
    return b.header(IAP_HEADER, TestJwts.token(email))
        .header(HttpHeaders.ACCEPT, "application/json");
  }
}
