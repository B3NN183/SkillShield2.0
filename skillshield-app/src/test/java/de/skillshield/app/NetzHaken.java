package de.skillshield.app;

import java.net.UnknownHostException;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Haken fuer die zweite JVM der Spurenmessung (datei-import-pdf T-1, V-14, AK-30): zaehlt jede Namensaufloesung des
 * Prozesses und verweigert sie. Wird nur ueber eine Dienstdatei {@code META-INF/services} geladen, die der Test fuer
 * die zweite JVM in einem eigenen Ordner anlegt; im normalen Testlauf ist sie nicht registriert. Nur Testcode.
 */
public final class NetzHaken extends InetAddressResolverProvider {

    /** Zahl der Aufloesungen seit dem Start der JVM. */
    static final AtomicInteger AUFLOESUNGEN = new AtomicInteger();

    /** Wird vom Dienstlader aufgerufen. */
    public NetzHaken() { }

    @Override
    public InetAddressResolver get(Configuration konfiguration) {
        return new InetAddressResolver() {
            @Override
            public java.util.stream.Stream<java.net.InetAddress> lookupByName(String host, LookupPolicy policy)
                    throws UnknownHostException {
                AUFLOESUNGEN.incrementAndGet();
                throw new UnknownHostException("gesperrt");
            }

            @Override
            public String lookupByAddress(byte[] addr) throws UnknownHostException {
                AUFLOESUNGEN.incrementAndGet();
                throw new UnknownHostException("gesperrt");
            }
        };
    }

    @Override
    public String name() {
        return "Zaehlhaken";
    }
}
