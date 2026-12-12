package br.com.vinisantosdev.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.net.http.HttpClient;
import java.time.Clock;

@Configuration
@EnableConfigurationProperties(BitcoinMarketProperties.class)
public class BitcoinMarketConfiguration {
    @Bean
    public HttpClient bitcoinMarketHttpClient(BitcoinMarketProperties properties) {
        properties.validar();
        return HttpClient.newBuilder().connectTimeout(properties.getConnectTimeout()).build();
    }

    @Bean
    public Clock bitcoinMarketClock() { return Clock.systemUTC(); }
}
