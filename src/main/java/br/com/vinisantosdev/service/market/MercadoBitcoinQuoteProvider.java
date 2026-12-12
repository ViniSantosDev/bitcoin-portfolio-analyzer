package br.com.vinisantosdev.service.market;

import br.com.vinisantosdev.config.BitcoinMarketProperties;
import br.com.vinisantosdev.model.CotacaoBitcoin.Falha;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Instant;

@Component
public class MercadoBitcoinQuoteProvider implements BitcoinQuoteProvider {
    private final HttpClient client;
    private final ObjectMapper mapper;
    private final BitcoinMarketProperties properties;

    public MercadoBitcoinQuoteProvider(HttpClient client, ObjectMapper mapper, BitcoinMarketProperties properties) {
        this.client = client;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Override
    public String fonte() { return "Mercado Bitcoin"; }

    @Override
    public Quote buscar() throws ProviderException {
        HttpRequest request = HttpRequest.newBuilder(properties.getBitcoinPriceUrl())
                .timeout(properties.getRequestTimeout()).header("Accept", "application/json").GET().build();
        final HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new ProviderException(Falha.TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException(Falha.INTERROMPIDA);
        } catch (IOException e) {
            throw new ProviderException(Falha.PROVEDOR_INDISPONIVEL);
        }

        if (response.statusCode() == 429) throw new ProviderException(Falha.LIMITE_REQUISICOES);
        if (response.statusCode() != 200) throw new ProviderException(Falha.PROVEDOR_INDISPONIVEL);
        try {
            String body = response.body();
            if (body == null || body.length() > 131072) throw new IllegalArgumentException();
            JsonNode ticker = mapper.readTree(body).path("ticker");
            JsonNode last = ticker.path("last"), date = ticker.path("date");
            if (!(last.isTextual() || last.isNumber()) || !(date.isTextual() || date.isNumber())) {
                throw new IllegalArgumentException();
            }
            BigDecimal price = new BigDecimal(last.asText());
            long timestamp = new BigDecimal(date.asText()).longValueExact();
            if (price.signum() <= 0 || price.precision() > 24 || price.scale() > 8 || timestamp <= 0) {
                throw new IllegalArgumentException();
            }
            return new Quote(price, Instant.ofEpochSecond(timestamp));
        } catch (IOException | RuntimeException e) {
            throw new ProviderException(Falha.RESPOSTA_INVALIDA);
        }
    }
}
