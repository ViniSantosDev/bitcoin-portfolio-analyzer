package br.com.vinisantosdev.service;

import br.com.vinisantosdev.config.BitcoinMarketProperties;
import br.com.vinisantosdev.model.CotacaoBitcoin;
import br.com.vinisantosdev.model.CotacaoBitcoin.Estado;
import br.com.vinisantosdev.model.CotacaoBitcoin.Falha;
import br.com.vinisantosdev.service.market.BitcoinQuoteProvider;
import br.com.vinisantosdev.service.market.BitcoinQuoteProvider.ProviderException;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class BitcoinPriceService {
    private final BitcoinQuoteProvider provider;
    private final Clock clock;
    private final BitcoinMarketProperties properties;
    private BitcoinQuoteProvider.Quote cached;
    private Instant obtidaEm;
    private Instant proximaTentativa;
    private Falha ultimaFalha;

    public BitcoinPriceService(BitcoinQuoteProvider provider, Clock clock, BitcoinMarketProperties properties) {
        properties.validar();
        this.provider = provider;
        this.clock = clock;
        this.properties = properties;
    }

    /** Serializa a atualização para evitar chamadas simultâneas ao provedor. */
    public synchronized CotacaoBitcoin getCotacaoAtual() {
        Instant now = clock.instant();
        if (atual(now) || (proximaTentativa != null && now.isBefore(proximaTentativa))) return snapshot(now);
        try {
            var quote = provider.buscar();
            now = clock.instant();
            if (quote == null || quote.preco() == null || quote.preco().signum() <= 0
                    || quote.instante() == null || quote.instante().isAfter(now.plusSeconds(60))) {
                throw new ProviderException(Falha.RESPOSTA_INVALIDA);
            }
            if (Duration.between(quote.instante(), now).compareTo(properties.getMaxStale()) > 0) {
                throw new ProviderException(Falha.DADOS_EXPIRADOS);
            }
            if (cached != null && quote.instante().isBefore(cached.instante())) {
                throw new ProviderException(Falha.RESPOSTA_INVALIDA);
            }
            cached = quote;
            obtidaEm = now;
            ultimaFalha = null;
            proximaTentativa = now.plus(atual(now) ? properties.getCacheTtl() : properties.getRetryDelay());
        } catch (ProviderException e) {
            now = clock.instant();
            ultimaFalha = e.getFalha();
            proximaTentativa = now.plus(properties.getRetryDelay());
        }
        return snapshot(now);
    }

    private boolean atual(Instant now) {
        return cached != null && Duration.between(cached.instante(), now).compareTo(properties.getCacheTtl()) < 0
                && Duration.between(obtidaEm, now).compareTo(properties.getCacheTtl()) < 0;
    }

    private CotacaoBitcoin snapshot(Instant now) {
        Long age = cached == null ? null : Math.max(0, Duration.between(cached.instante(), now).getSeconds());
        boolean utilizavel = cached != null
                && Duration.between(cached.instante(), now).compareTo(properties.getMaxStale()) <= 0;
        Estado estado = !utilizavel ? Estado.INDISPONIVEL : atual(now) ? Estado.ATUAL : Estado.DESATUALIZADA;
        Falha failure = ultimaFalha;
        if (!utilizavel && cached != null && failure == null) failure = Falha.DADOS_EXPIRADOS;
        return new CotacaoBitcoin(utilizavel ? cached.preco() : null, "BRL", provider.fonte(),
                cached == null ? null : cached.instante(), obtidaEm, now, age, estado, failure);
    }
}
