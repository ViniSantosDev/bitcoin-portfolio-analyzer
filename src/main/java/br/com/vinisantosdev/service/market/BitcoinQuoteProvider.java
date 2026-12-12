package br.com.vinisantosdev.service.market;

import br.com.vinisantosdev.model.CotacaoBitcoin.Falha;
import java.math.BigDecimal;
import java.time.Instant;

public interface BitcoinQuoteProvider {
    String fonte();
    Quote buscar() throws ProviderException;
    record Quote(BigDecimal preco, Instant instante) {}

    class ProviderException extends Exception {
        private final Falha falha;
        public ProviderException(Falha falha) {
            super(falha.name());
            this.falha = falha;
        }
        public Falha getFalha() { return falha; }
    }
}
