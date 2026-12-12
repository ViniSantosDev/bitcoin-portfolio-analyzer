package br.com.vinisantosdev.service.market;

import br.com.vinisantosdev.config.BitcoinMarketProperties;
import br.com.vinisantosdev.model.CotacaoBitcoin.Falha;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.*;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MercadoBitcoinQuoteProviderTest {
    private final HttpClient client = mock(HttpClient.class);
    private final BitcoinMarketProperties config = new BitcoinMarketProperties();
    private final MercadoBitcoinQuoteProvider provider = new MercadoBitcoinQuoteProvider(client, new ObjectMapper(), config);

    @Test
    void lePrecoEDateEAplicaTimeoutConfigurado() throws Exception {
        response(200, "{\"ticker\":{\"last\":\"300000.25\",\"date\":\"1736510400\"}}");
        var quote = provider.buscar();
        assertEquals(new BigDecimal("300000.25"), quote.preco());
        assertEquals(Instant.ofEpochSecond(1736510400), quote.instante());
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertEquals(config.getRequestTimeout(), request.getValue().timeout().orElseThrow());
        assertEquals(config.getBitcoinPriceUrl(), request.getValue().uri());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "<html>erro</html>",
            "{\"ticker\":{\"last\":\"0\",\"date\":1736510400}}",
            "{\"ticker\":{\"last\":\"-1\",\"date\":1736510400}}",
            "{\"ticker\":{\"last\":\"NaN\",\"date\":1736510400}}",
            "{\"ticker\":{\"last\":300000,\"date\":0}}",
            "{\"ticker\":{\"last\":300000,\"date\":1736510400.5}}",
            "{\"ticker\":{\"last\":300000}}"})
    void rejeitaPayloadSemPrecoOuTimestampValidos(String body) throws Exception {
        response(200, body);
        assertEquals(Falha.RESPOSTA_INVALIDA,
                assertThrows(BitcoinQuoteProvider.ProviderException.class, provider::buscar).getFalha());
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 503, 404})
    void traduzFalhasHttpSemUsarPrecoDoCorpo(int status) throws Exception {
        response(status, "{\"ticker\":{\"last\":300000,\"date\":1736510400}}");
        var failure = assertThrows(BitcoinQuoteProvider.ProviderException.class, provider::buscar);
        assertEquals(status == 429 ? Falha.LIMITE_REQUISICOES : Falha.PROVEDOR_INDISPONIVEL, failure.getFalha());
    }

    @Test
    void traduzTimeoutSemPrecoPadrao() throws Exception {
        when(client.send(any(), any(HttpResponse.BodyHandler.class))).thenThrow(new HttpTimeoutException("timeout"));
        assertEquals(Falha.TIMEOUT,
                assertThrows(BitcoinQuoteProvider.ProviderException.class, provider::buscar).getFalha());
    }

    @Test
    void traduzErroDeRede() throws Exception {
        when(client.send(any(), any(HttpResponse.BodyHandler.class))).thenThrow(new IOException("rede"));
        assertEquals(Falha.PROVEDOR_INDISPONIVEL,
                assertThrows(BitcoinQuoteProvider.ProviderException.class, provider::buscar).getFalha());
    }

    @Test
    void preservaInterrupcaoDaThread() throws Exception {
        when(client.send(any(), any(HttpResponse.BodyHandler.class))).thenThrow(new InterruptedException());
        try {
            assertEquals(Falha.INTERROMPIDA,
                    assertThrows(BitcoinQuoteProvider.ProviderException.class, provider::buscar).getFalha());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @SuppressWarnings("unchecked")
    private void response(int status, String body) throws Exception {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(client.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn(response);
    }
}
