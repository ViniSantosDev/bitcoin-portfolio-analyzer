package br.com.vinisantosdev.config;

import org.junit.jupiter.api.Test;
import java.net.URI;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;

class BitcoinMarketPropertiesTest {
    @Test
    void rejeitaPrazosInvalidos() {
        var properties = new BitcoinMarketProperties();
        properties.setCacheTtl(Duration.ZERO);
        assertThrows(IllegalArgumentException.class, properties::validar);
    }

    @Test
    void limiteDeCacheAntigoNaoPodeSerMenorQueTtl() {
        var properties = new BitcoinMarketProperties();
        properties.setMaxStale(Duration.ofSeconds(10));
        assertThrows(IllegalArgumentException.class, properties::validar);
    }

    @Test
    void exigeHttpsSemCredenciais() {
        var properties = new BitcoinMarketProperties();
        properties.setBitcoinPriceUrl(URI.create("http://example.test/ticker"));
        assertThrows(IllegalArgumentException.class, properties::validar);
        properties.setBitcoinPriceUrl(URI.create("https://user:secret@example.test/ticker"));
        assertThrows(IllegalArgumentException.class, properties::validar);
    }
}
