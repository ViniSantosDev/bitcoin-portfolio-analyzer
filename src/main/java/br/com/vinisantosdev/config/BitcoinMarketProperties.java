package br.com.vinisantosdev.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;
import java.time.Duration;

@ConfigurationProperties(prefix = "bitfolio.api")
public class BitcoinMarketProperties {
    private URI bitcoinPriceUrl = URI.create("https://www.mercadobitcoin.net/api/BTC/ticker/");
    private Duration connectTimeout = Duration.ofSeconds(2);
    private Duration requestTimeout = Duration.ofSeconds(5);
    private Duration cacheTtl = Duration.ofSeconds(60);
    private Duration maxStale = Duration.ofMinutes(15);
    private Duration retryDelay = Duration.ofSeconds(30);

    public void validar() {
        if (bitcoinPriceUrl == null || !"https".equals(bitcoinPriceUrl.getScheme())
                || bitcoinPriceUrl.getHost() == null || bitcoinPriceUrl.getUserInfo() != null) {
            throw new IllegalArgumentException("A URL de mercado deve ser HTTPS, sem credenciais.");
        }
        for (Duration duration : new Duration[]{connectTimeout, requestTimeout, cacheTtl, maxStale, retryDelay}) {
            if (duration == null || duration.isNegative() || duration.isZero()) {
                throw new IllegalArgumentException("Os prazos de mercado devem ser positivos.");
            }
        }
        if (maxStale.compareTo(cacheTtl) < 0) {
            throw new IllegalArgumentException("max-stale deve ser maior ou igual a cache-ttl.");
        }
    }

    public URI getBitcoinPriceUrl() { return bitcoinPriceUrl; }
    public void setBitcoinPriceUrl(URI value) { bitcoinPriceUrl = value; }
    public Duration getConnectTimeout() { return connectTimeout; }
    public void setConnectTimeout(Duration value) { connectTimeout = value; }
    public Duration getRequestTimeout() { return requestTimeout; }
    public void setRequestTimeout(Duration value) { requestTimeout = value; }
    public Duration getCacheTtl() { return cacheTtl; }
    public void setCacheTtl(Duration value) { cacheTtl = value; }
    public Duration getMaxStale() { return maxStale; }
    public void setMaxStale(Duration value) { maxStale = value; }
    public Duration getRetryDelay() { return retryDelay; }
    public void setRetryDelay(Duration value) { retryDelay = value; }
}
