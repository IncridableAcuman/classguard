package uz.classguard.platform.internal.web;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.catalina.connector.Connector;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ssl.SslBundleRegistry;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.classguard.platform.api.TlsCertificates;
import uz.classguard.platform.internal.config.ClassGuardConfiguration;
import uz.classguard.platform.internal.secret.SecretFilePolicy;

/** Map 13.14 (D-255): the TLS files are watched when the server runs with its checked configuration. */
@Configuration(proxyBeanMethods = false)
class TlsReloadConfiguration {

    private final AtomicReference<TomcatWebServer> server = new AtomicReference<>();

    @Bean
    ApplicationListener<WebServerInitializedEvent> tlsReloadServer() {
        return event -> {
            if (event.getWebServer() instanceof TomcatWebServer tomcat) {
                server.set(tomcat);
            }
        };
    }

    @Bean(destroyMethod = "close")
    TlsCertificates tlsCertificates(ObjectProvider<ClassGuardConfiguration> configuration,
            ObjectProvider<SslBundles> bundles, ObjectProvider<SslBundleRegistry> registry) {
        ClassGuardConfiguration c = configuration.getIfAvailable();
        SslBundles b = bundles.getIfAvailable();
        SslBundleRegistry r = registry.getIfAvailable();
        if (c == null || b == null || r == null) {
            return new Closeable();
        }
        return TlsCertificateReload.start(c, b, r, this::connectors, new SecretFilePolicy(), Clock.systemUTC());
    }

    private Collection<Connector> connectors() {
        TomcatWebServer tomcat = server.get();
        return tomcat == null ? List.of() : List.of(tomcat.getTomcat().getService().findConnectors());
    }

    /** {@link TlsCertificates#NONE} with a close method for the bean's destroy method. */
    private static final class Closeable implements TlsCertificates, AutoCloseable {
        @Override
        public List<Status> status() {
            return List.of();
        }

        @Override
        public void checkNow() {
        }

        @Override
        public void close() {
        }
    }
}
