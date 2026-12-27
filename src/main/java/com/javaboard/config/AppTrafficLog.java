package com.javaboard.config;

import com.javaboard.service.analytics.AppTrafficCounter;
import com.javaboard.service.visitor.AppPlatform;
import org.apache.catalina.AccessLog;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ValveBase;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.tomcat.ConfigurableTomcatWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import java.io.IOException;

/**
 * Tells {@link AppTrafficCounter} of every answered request that carries the app's platform ({@link AppPlatform#HEADER}).
 * It stands where Tomcat writes its access log, since only there is the size known as it was sent: a filter sees the
 * answer before Tomcat compresses it.
 */
@Component
class AppTrafficLog implements WebServerFactoryCustomizer<ConfigurableTomcatWebServerFactory> {

    /** Asked for when a request comes, so that the web server does not pull the database in before its turn. */
    private final ObjectProvider<AppTrafficCounter> counter;

    AppTrafficLog(ObjectProvider<AppTrafficCounter> counter) {
        this.counter = counter;
    }

    @Override
    public void customize(ConfigurableTomcatWebServerFactory factory) {
        factory.addEngineValves(new TrafficValve(counter));
    }

    private static final class TrafficValve extends ValveBase implements AccessLog {

        private final ObjectProvider<AppTrafficCounter> counter;

        TrafficValve(ObjectProvider<AppTrafficCounter> counter) {
            super(true);
            this.counter = counter;
        }

        @Override
        public void invoke(Request request, Response response) throws IOException, ServletException {
            getNext().invoke(request, response);
        }

        /** Called by Tomcat once the whole answer is written. */
        @Override
        public void log(Request request, Response response, long time) {
            AppPlatform.of(request).ifPresent(platform ->
                    counter.getObject().count(platform, response.getBytesWritten(false)));
        }

        @Override
        public void setRequestAttributesEnabled(boolean enabled) {
            // For the addresses of a written log; none is written here.
        }

        @Override
        public boolean getRequestAttributesEnabled() {
            return false;
        }
    }
}
