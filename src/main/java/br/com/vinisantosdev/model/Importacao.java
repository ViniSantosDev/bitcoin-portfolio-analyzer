package br.com.vinisantosdev.model;

import br.com.vinisantosdev.enums.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class Importacao {
    private Importacao() {}

    /** Snapshot imutável: o preview/retorno da API não pode alterar o armazenamento. */
    public record Lancamento(UUID id, TransactionType tipo, BigDecimal quantidadeBTC, BigDecimal valorBRL,
            BigDecimal taxas, LocalDateTime data, String descricao, String arquivoOrigem) {
        public static Lancamento de(Transacao tx) {
            return new Lancamento(tx.getId(), tx.getTipo(), tx.getQuantidadeBTC(), tx.getValorBRL(),
                    tx.getTaxas(), tx.getData(), tx.getDescricao(), tx.getArquivoOrigem());
        }
        public Transacao transacao() {
            var tx = new Transacao(tipo, quantidadeBTC, valorBRL, taxas, data, descricao, arquivoOrigem);
            tx.setId(id);
            return tx;
        }
    }

    public record Portfolio(UUID id, String nome, long versao, List<Lancamento> transacoes, List<String> avisos) {
        public Portfolio { transacoes = List.copyOf(transacoes); avisos = List.copyOf(avisos); }
    }
    public record Preview(UUID id, UUID portfolioId, long versao, Instant expiraEm,
            List<Lancamento> transacoes, List<String> avisos) {
        public Preview { transacoes = List.copyOf(transacoes); avisos = List.copyOf(avisos); }
    }
    public record Confirmacao(UUID importacaoId, UUID portfolioId, int adicionadas, int total, long versao) {}
}
