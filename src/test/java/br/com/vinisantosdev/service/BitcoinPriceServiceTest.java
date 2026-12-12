package br.com.vinisantosdev.service;

import br.com.vinisantosdev.config.BitcoinMarketProperties;
import br.com.vinisantosdev.model.CotacaoBitcoin.Estado;
import br.com.vinisantosdev.model.CotacaoBitcoin.Falha;
import br.com.vinisantosdev.service.market.BitcoinQuoteProvider;
import br.com.vinisantosdev.service.market.BitcoinQuoteProvider.ProviderException;
import br.com.vinisantosdev.service.market.BitcoinQuoteProvider.Quote;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BitcoinPriceServiceTest {
    private final BitcoinQuoteProvider provider = mock(BitcoinQuoteProvider.class);
    private final MutableClock clock = new MutableClock();
    private BitcoinPriceService service;

    @BeforeEach
    void setup() {
        var config = new BitcoinMarketProperties();
        config.setMaxStale(Duration.ofMinutes(5));
        when(provider.fonte()).thenReturn("Provedor sintético");
        service = new BitcoinPriceService(provider, clock, config);
    }

    @Test
    void retornaMoedaFonteDataEIdadeComPrecoRealDoProvedor() throws Exception {
        when(provider.buscar()).thenReturn(quote(clock.instant()));
        var result = service.getCotacaoAtual();
        assertEquals(new BigDecimal("300000.25"), result.preco());
        assertEquals("BRL", result.moeda());
        assertEquals("Provedor sintético", result.fonte());
        assertEquals(clock.instant(), result.instante());
        assertEquals(clock.instant(), result.obtidaEm());
        assertEquals(0L, result.idadeSegundos());
        assertEquals(Estado.ATUAL, result.estado());
    }

    @Test
    void usaCacheSemNovaChamadaDentroDoPrazo() throws Exception {
        when(provider.buscar()).thenReturn(quote(clock.instant()));
        var first = service.getCotacaoAtual();
        clock.advance(59);
        var result = service.getCotacaoAtual();
        assertEquals(first.obtidaEm(), result.obtidaEm());
        assertEquals(59L, result.idadeSegundos());
        verify(provider, times(1)).buscar();
    }

    @Test
    void atualizaExatamenteNaExpiracaoDoCache() throws Exception {
        when(provider.buscar()).thenAnswer(invocation -> quote(clock.instant()));
        service.getCotacaoAtual();
        clock.advance(60);
        var result = service.getCotacaoAtual();
        assertEquals(Estado.ATUAL, result.estado());
        assertEquals(0L, result.idadeSegundos());
        verify(provider, times(2)).buscar();
    }

    @Test
    void erroSemCacheNaoInventaPrecoOuZero() throws Exception {
        when(provider.buscar()).thenThrow(new ProviderException(Falha.TIMEOUT));
        var result = service.getCotacaoAtual();
        assertEquals(Estado.INDISPONIVEL, result.estado());
        assertNull(result.preco());
        assertNull(result.instante());
        assertFalse(result.disponivel());
        assertEquals(Falha.TIMEOUT, result.erroAtualizacao());
    }

    @Test
    void falhaUsaUltimoPrecoComIdadeESinalizacao() throws Exception {
        when(provider.buscar()).thenReturn(quote(clock.instant()))
                .thenThrow(new ProviderException(Falha.PROVEDOR_INDISPONIVEL));
        var first = service.getCotacaoAtual();
        clock.advance(60);
        var result = service.getCotacaoAtual();
        assertEquals(Estado.DESATUALIZADA, result.estado());
        assertEquals(first.preco(), result.preco());
        assertEquals(first.instante(), result.instante());
        assertEquals(60L, result.idadeSegundos());
        assertEquals(Falha.PROVEDOR_INDISPONIVEL, result.erroAtualizacao());
    }

    @Test
    void cacheAntigoDemaisFicaIndisponivelAposLimite() throws Exception {
        when(provider.buscar()).thenReturn(quote(clock.instant()))
                .thenThrow(new ProviderException(Falha.TIMEOUT));
        service.getCotacaoAtual();
        clock.advance(300);
        assertEquals(Estado.DESATUALIZADA, service.getCotacaoAtual().estado());
        clock.advance(1);
        var result = service.getCotacaoAtual();
        assertEquals(Estado.INDISPONIVEL, result.estado());
        assertNull(result.preco());
        assertEquals(301L, result.idadeSegundos());
        verify(provider, times(2)).buscar();
    }

    @Test
    void respeitaIntervaloEntreTentativasApos429ERecupera() throws Exception {
        when(provider.buscar()).thenThrow(new ProviderException(Falha.LIMITE_REQUISICOES))
                .thenAnswer(invocation -> quote(clock.instant()));
        assertEquals(Falha.LIMITE_REQUISICOES, service.getCotacaoAtual().erroAtualizacao());
        clock.advance(29);
        assertEquals(Estado.INDISPONIVEL, service.getCotacaoAtual().estado());
        verify(provider, times(1)).buscar();
        clock.advance(1);
        var result = service.getCotacaoAtual();
        assertEquals(Estado.ATUAL, result.estado());
        assertNull(result.erroAtualizacao());
        verify(provider, times(2)).buscar();
    }

    @Test
    void timestampAntigoNaoFicaAtualSoPorqueRespostaAcabouDeChegar() throws Exception {
        when(provider.buscar()).thenReturn(quote(clock.instant().minusSeconds(90)));
        var result = service.getCotacaoAtual();
        assertEquals(Estado.DESATUALIZADA, result.estado());
        assertEquals(90L, result.idadeSegundos());
        service.getCotacaoAtual();
        verify(provider, times(1)).buscar();
    }

    @Test
    void rejeitaDadosJaExpiradosNaPrimeiraResposta() throws Exception {
        when(provider.buscar()).thenReturn(quote(clock.instant().minusSeconds(301)));
        var result = service.getCotacaoAtual();
        assertEquals(Estado.INDISPONIVEL, result.estado());
        assertNull(result.preco());
        assertEquals(Falha.DADOS_EXPIRADOS, result.erroAtualizacao());
    }

    @Test
    void rejeitaTimestampFuturoEPrecoNaoPositivo() throws Exception {
        when(provider.buscar()).thenReturn(quote(clock.instant().plusSeconds(120)))
                .thenReturn(new Quote(BigDecimal.ZERO, clock.instant()));
        assertEquals(Falha.RESPOSTA_INVALIDA, service.getCotacaoAtual().erroAtualizacao());
        clock.advance(30);
        assertNull(service.getCotacaoAtual().preco());
    }

    @Test
    void respostaMaisAntigaNaoSubstituiUltimaCotacaoConhecida() throws Exception {
        var original = quote(clock.instant());
        when(provider.buscar()).thenReturn(original)
                .thenReturn(new Quote(new BigDecimal("290000"), original.instante().minusSeconds(30)));
        service.getCotacaoAtual();
        clock.advance(60);
        var result = service.getCotacaoAtual();
        assertEquals(original.preco(), result.preco());
        assertEquals(original.instante(), result.instante());
        assertEquals(Estado.DESATUALIZADA, result.estado());
        assertEquals(Falha.RESPOSTA_INVALIDA, result.erroAtualizacao());
    }

    private Quote quote(Instant date) { return new Quote(new BigDecimal("300000.25"), date); }

    private static class MutableClock extends Clock {
        private Instant instant = Instant.parse("2025-01-10T12:00:00Z");
        void advance(long seconds) { instant = instant.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
        @Override public Instant instant() { return instant; }
    }
}
