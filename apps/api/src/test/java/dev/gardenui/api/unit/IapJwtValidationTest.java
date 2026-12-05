package dev.gardenui.api.unit;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gardenui.api.config.IapJwtValidators;
import dev.gardenui.api.support.TestJwts;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/** A-U6 · threat S1. */
class IapJwtValidationTest {

  private static JwtDecoder decoder(String exactAudience) {
    return TestJwts.decoder(
        IapJwtValidators.create(TestJwts.ISSUER, exactAudience, TestJwts.PROJECT_NUMBER));
  }

  private static boolean valid(JwtDecoder d, String token) {
    try {
      d.decode(token);
      return true;
    } catch (JwtException e) {
      return false;
    }
  }

  @Test
  void acceptsValidToken() {
    assertThat(valid(decoder(null), TestJwts.token(TestJwts.VIEWER))).isTrue();
    assertThat(valid(decoder(TestJwts.AUDIENCE), TestJwts.token(TestJwts.VIEWER))).isTrue();
  }

  @Test
  void rejectsWrongIssuer() {
    var t =
        TestJwts.token(
            "https://evil.example", TestJwts.AUDIENCE, "a@b.c", Instant.now().plusSeconds(60));
    assertThat(valid(decoder(null), t)).isFalse();
  }

  @Test
  void rejectsAudienceOfOtherProject() {
    var t =
        TestJwts.token(
            TestJwts.ISSUER,
            "/projects/999/global/backendServices/42",
            "a@b.c",
            Instant.now().plusSeconds(60));
    assertThat(valid(decoder(null), t)).isFalse();
  }

  @Test
  void exactAudienceRejectsOtherBackendOfSameProject() {
    var t =
        TestJwts.token(
            TestJwts.ISSUER,
            "/projects/" + TestJwts.PROJECT_NUMBER + "/global/backendServices/7",
            "a@b.c",
            Instant.now().plusSeconds(60));
    assertThat(valid(decoder(null), t)).isTrue();
    assertThat(valid(decoder(TestJwts.AUDIENCE), t)).isFalse();
  }

  @Test
  void rejectsExpiredToken() {
    var t =
        TestJwts.token(
            TestJwts.ISSUER, TestJwts.AUDIENCE, "a@b.c", Instant.now().minusSeconds(600));
    assertThat(valid(decoder(null), t)).isFalse();
  }

  @Test
  void rejectsForeignSignatureAndAlgNone() {
    assertThat(valid(decoder(null), TestJwts.tokenSignedByOtherKey("a@b.c"))).isFalse();
    String header =
        java.util.Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString("{\"alg\":\"none\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    String body =
        java.util.Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                ("{\"iss\":\""
                        + TestJwts.ISSUER
                        + "\",\"aud\":\""
                        + TestJwts.AUDIENCE
                        + "\",\"exp\":4102444800}")
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    assertThat(valid(decoder(null), header + "." + body + ".")).isFalse();
  }
}
