package com.javaboard.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * {@link FakeGoogle} for a service account: writes its key file (a key made for the test, never a real one), and gives an
 * access token when the signed JWT is by that key and asks for the scope.
 */
abstract class FakeServiceAccount extends FakeGoogle {

    static final String PROJECT = "javaboard-test";

    private final KeyPair keys;
    private final Path credentials;
    private final String email;
    private final String scope;
    public final List<String> assertions = new CopyOnWriteArrayList<>();

    protected FakeServiceAccount(String account, String scope) {
        this.email = account + "@" + PROJECT + ".iam.gserviceaccount.com";
        this.scope = scope;
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            keys = generator.generateKeyPair();
            credentials = Files.createTempFile("google-test", ".json");
            credentials.toFile().deleteOnExit();
            var pem = "-----BEGIN PRIVATE KEY-----\n"
                    + Base64.getMimeEncoder().encodeToString(keys.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n";
            var file = json.createObjectNode().put("type", "service_account").put("project_id", PROJECT)
                    .put("client_email", email).put("private_key", pem).put("token_uri", baseUrl() + "/token");
            Files.writeString(credentials, json.writeValueAsString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    protected String token(Map<String, String> form) {
        var assertion = form.get("assertion");
        assertions.add(assertion);
        return verifies(assertion) ? "{\"access_token\":\"" + ACCESS_TOKEN + "\",\"expires_in\":3600}" : null;
    }

    public Path credentials() {
        return credentials;
    }

    private boolean verifies(String jwt) {
        try {
            var parts = jwt.split("\\.");
            var signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(keys.getPublic());
            signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            var claims = json.readTree(Base64.getUrlDecoder().decode(parts[1]));
            return signature.verify(Base64.getUrlDecoder().decode(parts[2]))
                    && claims.path("iss").asString().equals(email) && claims.path("scope").asString().equals(scope)
                    && claims.path("aud").asString().equals(baseUrl() + "/token");
        } catch (Exception e) {
            return false;
        }
    }
}
