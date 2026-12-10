package com.scenesense.security;

import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The ES256 signing key pair. Loaded from configured PEM keys, or generated at startup when
 * ephemeral keys are explicitly allowed. Any other combination stops startup.
 */
public final class JwtKeys {

  private static final Logger log = LoggerFactory.getLogger(JwtKeys.class);

  private final ECKey jwk;

  private JwtKeys(ECPublicKey publicKey, ECPrivateKey privateKey) {
    if (publicKey.getParams().getCurve().getField().getFieldSize() != 256) {
      throw new IllegalStateException("JWT keys must use the P-256 curve (ES256)");
    }
    this.jwk =
        new ECKey.Builder(Curve.P_256, publicKey)
            .privateKey(privateKey)
            .keyID(keyId(publicKey))
            .build();
  }

  public static JwtKeys from(JwtProperties properties) {
    if (properties.hasConfiguredKeys()) {
      try {
        KeyFactory factory = KeyFactory.getInstance("EC");
        var publicKey =
            (ECPublicKey)
                factory.generatePublic(new X509EncodedKeySpec(pem(properties.publicKey())));
        var privateKey =
            (ECPrivateKey)
                factory.generatePrivate(new PKCS8EncodedKeySpec(pem(properties.privateKey())));
        return new JwtKeys(publicKey, privateKey);
      } catch (GeneralSecurityException | IllegalArgumentException | ClassCastException e) {
        throw new IllegalStateException(
            "JWT_PRIVATE_KEY / JWT_PUBLIC_KEY are not a valid EC P-256 PEM key pair", e);
      }
    }
    if (!properties.allowEphemeralKeys()) {
      throw new IllegalStateException(
          "JWT_PRIVATE_KEY and JWT_PUBLIC_KEY must be set. Ephemeral keys are not allowed in this"
              + " environment (scenesense.jwt.allow-ephemeral-keys=false).");
    }
    log.warn(
        "No JWT keys configured: using an ephemeral key pair. All sessions end when the API"
            + " restarts. Never use this outside local development.");
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(new ECGenParameterSpec("secp256r1"));
      KeyPair pair = generator.generateKeyPair();
      return new JwtKeys((ECPublicKey) pair.getPublic(), (ECPrivateKey) pair.getPrivate());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Could not generate an ephemeral JWT key pair", e);
    }
  }

  public ECKey jwk() {
    return jwk;
  }

  public ECKey publicJwk() {
    return jwk.toPublicJWK();
  }

  private static byte[] pem(String value) {
    String base64 =
        value
            .replaceAll("-----BEGIN [A-Z ]+-----", "")
            .replaceAll("-----END [A-Z ]+-----", "")
            .replace("\\n", "")
            .replaceAll("\\s", "");
    return Base64.getDecoder().decode(base64);
  }

  private static String keyId(ECPublicKey key) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
      return HexFormat.of().formatHex(digest, 0, 8);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  @Override
  public String toString() {
    return "JwtKeys[kid=" + jwk.getKeyID() + "]";
  }
}
