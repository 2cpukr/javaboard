package com.javaboard.config;

import org.apache.catalina.Server;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.RemoteIpValve;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.tomcat.ConfigurableTomcatWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Believes a proxy's {@code X-Forwarded-*} only with the secret the site shares with its nginx
 * ({@code JAVABOARD_PROXY_SECRET}, sent as {@value #HEADER}). Tomcat trusts those headers from any internal address (without the
 * prod profile from this computer only, application.yml), so without it another account of the same server, or a machine on the internal network, could connect to the application
 * itself and make up a visitor's address (the administrators' allowed IPs, the sign-in limits per IP). A request
 * without the secret counts as coming from the address it really came from. No secret: as Tomcat decides.
 */
@Component
class ProxySecret implements WebServerFactoryCustomizer<ConfigurableTomcatWebServerFactory> {

    static final String HEADER = "X-Javaboard-Proxy";
    private static final int MIN_LENGTH = 32;

    private final byte[] secret;

    ProxySecret(@Value("${javaboard.security.proxy-secret:}") String secret) {
        var given = secret.strip();
        if (!given.isEmpty() && given.length() < MIN_LENGTH) {
            throw new IllegalStateException("JAVABOARD_PROXY_SECRET must be at least " + MIN_LENGTH
                    + " characters (openssl rand -hex 32)");
        }
        this.secret = given.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void customize(ConfigurableTomcatWebServerFactory factory) {
        if (secret.length > 0) {
            factory.addServerCustomizers(this::requireSecret);
        }
    }

    /** Puts a valve that asks for the secret in place of the one Spring Boot added to read the headers, set alike. */
    private void requireSecret(Server server) {
        for (var service : server.findServices()) {
            var pipeline = service.getContainer().getPipeline();
            for (var valve : pipeline.getValves()) {
                if (valve instanceof RemoteIpValve reading) {
                    pipeline.removeValve(reading);
                    pipeline.addValve(new SecretValve(secret, reading));
                }
            }
        }
    }

    private static final class SecretValve extends RemoteIpValve {

        private final byte[] secret;

        SecretValve(byte[] secret, RemoteIpValve settings) {
            this.secret = secret;
            setRemoteIpHeader(settings.getRemoteIpHeader());
            setProxiesHeader(settings.getProxiesHeader());
            setProtocolHeader(settings.getProtocolHeader());
            setProtocolHeaderHttpsValue(settings.getProtocolHeaderHttpsValue());
            setHostHeader(settings.getHostHeader());
            setPortHeader(settings.getPortHeader());
            setInternalProxies(settings.getInternalProxies());
            setTrustedProxies(settings.getTrustedProxies());
        }

        @Override
        public void invoke(Request request, Response response) throws IOException, ServletException {
            var sent = request.getHeader(HEADER);
            // Never further than here: the application neither sees nor logs it.
            request.getCoyoteRequest().getMimeHeaders().removeHeader(HEADER);
            if (sent != null && MessageDigest.isEqual(secret, sent.getBytes(StandardCharsets.UTF_8))) {
                super.invoke(request, response);
            } else {
                getNext().invoke(request, response);
            }
        }
    }
}
