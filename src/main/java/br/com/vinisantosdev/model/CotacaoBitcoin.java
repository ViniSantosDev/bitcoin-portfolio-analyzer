package br.com.vinisantosdev.model;

import java.math.BigDecimal;
import java.time.Instant;

/** Cotação spot para avaliação atual, nunca para preencher o custo de uma compra antiga. */
public record CotacaoBitcoin(BigDecimal preco, String moeda, String fonte, Instant instante,
        Instant obtidaEm, Instant consultadaEm, Long idadeSegundos, Estado estado, Falha erroAtualizacao) {
    public enum Estado { ATUAL, DESATUALIZADA, INDISPONIVEL }
    public enum Falha { TIMEOUT, LIMITE_REQUISICOES, PROVEDOR_INDISPONIVEL, RESPOSTA_INVALIDA, DADOS_EXPIRADOS, INTERROMPIDA }

    public boolean disponivel() {
        return preco != null && estado != Estado.INDISPONIVEL;
    }
}
