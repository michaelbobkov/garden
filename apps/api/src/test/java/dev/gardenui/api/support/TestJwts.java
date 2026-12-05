package dev.gardenui.api.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.security.InvalidAlgorithmParameterException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Date;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Signs IAP-shaped ES256 JWTs with a test-only key pair. */
public final class TestJwts {

  public static final String ISSUER = "https://cloud.google.com/iap";
  public static final String PROJECT_NUMBER = "123456789012";
  public static final String AUDIENCE =
      "/projects/" + PROJECT_NUMBER + "/global/backendServices/42";
  public static final String OPERATOR = "operator@example.com";
  public static final String VIEWER = "viewer@example.com";

  private static final KeyPair KEYS = generate();
  private static final KeyPair OTHER_KEYS = generate();

  private TestJwts() {}

  public static ECPublicKey publicKey() {
    return (ECPublicKey) KEYS.getPublic();
  }

  /** Decoder equivalent to production (ES256 only) but backed by the test key instead of JWKS. */
  public static JwtDecoder decoder(OAuth2TokenValidator<Jwt> validator) {
    var jwk = new ECKey.Builder(Curve.P_256, publicKey()).keyID("test").build();
    var processor = new DefaultJWTProcessor<SecurityContext>();
    processor.setJWSKeySelector(
        new JWSVerificationKeySelector<>(
            JWSAlgorithm.ES256, new ImmutableJWKSet<>(new JWKSet(jwk))));
    var decoder = new NimbusJwtDecoder(processor);
    decoder.setJwtValidator(validator);
    return decoder;
  }

  public static String token(String email) {
    return sign(KEYS, ISSUER, AUDIENCE, email, Instant.now().plusSeconds(300));
  }

  public static String token(String issuer, String audience, String email, Instant expiry) {
    return sign(KEYS, issuer, audience, email, expiry);
  }

  public static String tokenSignedByOtherKey(String email) {
    return sign(OTHER_KEYS, ISSUER, AUDIENCE, email, Instant.now().plusSeconds(300));
  }

  private static String sign(KeyPair keys, String iss, String aud, String email, Instant exp) {
    try {
      var claims =
          new JWTClaimsSet.Builder()
              .issuer(iss)
              .audience(aud)
              .subject("accounts.google.com:1234")
              .claim("email", email)
              .issueTime(Date.from(Instant.now().minusSeconds(5)))
              .expirationTime(Date.from(exp))
              .build();
      var jwt =
          new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("test").build(), claims);
      jwt.sign(new ECDSASigner((ECPrivateKey) keys.getPrivate()));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  private static KeyPair generate() {
    try {
      var gen = KeyPairGenerator.getInstance("EC");
      gen.initialize(new ECGenParameterSpec("secp256r1"));
      return gen.generateKeyPair();
    } catch (NoSuchAlgorithmException | InvalidAlgorithmParameterException e) {
      throw new IllegalStateException(e);
    }
  }
}
