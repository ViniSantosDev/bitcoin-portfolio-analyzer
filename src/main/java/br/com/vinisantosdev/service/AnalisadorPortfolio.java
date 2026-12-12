// src/main/java/com/bitfolio/domain/services/AnalisadorPortfolio.java
package br.com.vinisantosdev.service;

import br.com.vinisantosdev.enums.TransactionType;
import br.com.vinisantosdev.model.Transacao;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

@Service
public class AnalisadorPortfolio {

    public ResumoPortfolio analisarPortfolio(List<Transacao> transacoes, BigDecimal precoAtualBTC) {
        if (precoAtualBTC != null && precoAtualBTC.signum() <= 0) {
            throw new IllegalArgumentException("O preço atual deve ser positivo quando informado.");
        }
        if (transacoes == null || transacoes.isEmpty()) {
            return criarResumoVazio(precoAtualBTC); //TODO: exception
        }

        // Filtra transações não nulas
        List<Transacao> transacoesValidas = transacoes.stream()
                .filter(Objects::nonNull)
                .toList();

        BigDecimal totalBTC = calcularTotalBTC(transacoesValidas);
        BigDecimal investimentoTotal = calcularInvestimentoTotal(transacoesValidas);
        BigDecimal precoMedio = calcularPrecoMedio(investimentoTotal, totalBTC);
        BigDecimal valorAtual = precoAtualBTC == null ? null : totalBTC.multiply(precoAtualBTC);
        BigDecimal lucroPrejuizo = valorAtual == null ? null : calcularLucroPrejuizoReal(transacoesValidas, valorAtual);
        BigDecimal percentualRentabilidade = lucroPrejuizo == null ? null
                : calcularPercentualRentabilidade(investimentoTotal, lucroPrejuizo);

        return new ResumoPortfolio(
                totalBTC,
                investimentoTotal,
                precoMedio,
                precoAtualBTC,
                valorAtual,
                lucroPrejuizo,
                percentualRentabilidade
        );
    }

    private ResumoPortfolio criarResumoVazio(BigDecimal precoAtualBTC) {
        return new ResumoPortfolio(
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                precoAtualBTC,
                precoAtualBTC == null ? null : BigDecimal.ZERO,
                precoAtualBTC == null ? null : BigDecimal.ZERO,
                precoAtualBTC == null ? null : BigDecimal.ZERO
        );
    }

    private BigDecimal calcularTotalBTC(List<Transacao> transacoes) {
        return transacoes.stream()
                .map(transacao -> {
                    if (transacao.getTipo() == TransactionType.COMPRA) {
                        return transacao.getQuantidadeBTC() != null ? transacao.getQuantidadeBTC() : BigDecimal.ZERO;
                    } else if (transacao.getTipo() == TransactionType.VENDA ||
                            transacao.getTipo() == TransactionType.TAXA_TRANSFERENCIA) {
                        return transacao.getQuantidadeBTC() != null ? transacao.getQuantidadeBTC().negate() : BigDecimal.ZERO;
                    }
                    return BigDecimal.ZERO;
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calcularInvestimentoTotal(List<Transacao> transacoes) {
        return transacoes.stream()
                .filter(transacao -> transacao.getTipo() == TransactionType.COMPRA)
                .map(Transacao::getCustoTotal)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calcularPrecoMedio(BigDecimal investimentoTotal, BigDecimal totalBTC) {
        if (totalBTC == null || totalBTC.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return investimentoTotal.divide(totalBTC, 8, RoundingMode.HALF_UP);
    }

    private BigDecimal calcularLucroPrejuizoReal(List<Transacao> transacoes, BigDecimal valorAtual) {
        BigDecimal totalGasto = transacoes.stream()
                .filter(transacao -> transacao.getTipo() == TransactionType.COMPRA)
                .map(Transacao::getCustoTotal)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalRecebido = transacoes.stream()
                .filter(transacao -> transacao.getTipo() == TransactionType.VENDA)
                .map(transacao -> transacao.getValorBRL() != null ? transacao.getValorBRL() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // As taxas de compra já estão incluídas em totalGasto por getCustoTotal().
        BigDecimal taxasForaDasCompras = transacoes.stream()
                .filter(transacao -> transacao.getTipo() != TransactionType.COMPRA)
                .map(transacao -> transacao.getTaxas() != null ? transacao.getTaxas() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return valorAtual
                .add(totalRecebido)
                .subtract(totalGasto)
                .subtract(taxasForaDasCompras);
    }

    private BigDecimal calcularPercentualRentabilidade(BigDecimal investimentoTotal, BigDecimal lucroPrejuizo) {
        if (investimentoTotal == null || investimentoTotal.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return lucroPrejuizo.divide(investimentoTotal, 6, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }

    public record ResumoPortfolio(
            BigDecimal totalBTC,
            BigDecimal investimentoTotal,
            BigDecimal precoMedio,
            BigDecimal precoAtualBTC,
            BigDecimal valorAtual,
            BigDecimal lucroPrejuizo,
            BigDecimal percentualRentabilidade
    ) {
        public boolean isAvaliacaoDisponivel() {
            return precoAtualBTC != null;
        }

        public boolean isLucro() {
            return lucroPrejuizo != null && lucroPrejuizo.compareTo(BigDecimal.ZERO) > 0;
        }

        public String getEmojiResultado() {
            return lucroPrejuizo == null ? "" : isLucro() ? "✅" : "❌";
        }

        public String getTextoResultado() {
            return lucroPrejuizo == null ? "Indisponível" : isLucro() ? "Lucro" : "Prejuízo";
        }
    }
}
