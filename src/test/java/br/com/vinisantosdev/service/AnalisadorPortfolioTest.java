package br.com.vinisantosdev.service;

import br.com.vinisantosdev.enums.TransactionType;
import br.com.vinisantosdev.model.Transacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnalisadorPortfolioTest {
    private final AnalisadorPortfolio analisador = new AnalisadorPortfolio();

    @Test
    void semCotacaoPreservaSaldoECustoSemInventarAvaliacao() {
        var resumo = analisador.analisarPortfolio(List.of(compra("0.2", "50000", "100")), null);
        decimal("0.2", resumo.totalBTC());
        decimal("50100", resumo.investimentoTotal());
        decimal("250500", resumo.precoMedio());
        assertNull(resumo.precoAtualBTC());
        assertNull(resumo.valorAtual());
        assertNull(resumo.lucroPrejuizo());
        assertNull(resumo.percentualRentabilidade());
        assertFalse(resumo.isAvaliacaoDisponivel());
        assertEquals("Indisponível", resumo.getTextoResultado());
        assertEquals("", resumo.getEmojiResultado());
    }

    @Test
    void resumoVazioSemPrecoNaoApresentaCotacaoZero() {
        var resumo = analisador.analisarPortfolio(List.of(), null);
        decimal("0", resumo.totalBTC());
        assertNull(resumo.precoAtualBTC());
        assertNull(resumo.valorAtual());
        assertNull(resumo.lucroPrejuizo());
    }

    @Test
    void rejeitaPrecoZeroOuNegativo() {
        assertThrows(IllegalArgumentException.class, () -> analisar("0", compra("1", "100000", "0")));
        assertThrows(IllegalArgumentException.class, () -> analisar("-1", compra("1", "100000", "0")));
    }

    @Test
    void descontaTaxaDeCompraUmaUnicaVez() {
        var resumo = analisar("100000", compra("1", "100000", "1000"));

        decimal("1", resumo.totalBTC());
        decimal("101000", resumo.investimentoTotal());
        decimal("101000", resumo.precoMedio());
        decimal("-1000", resumo.lucroPrejuizo());
    }

    @Test
    void somaCustosDeMultiplasComprasSemRepetirTaxas() {
        var resumo = analisar("100000",
                compra("0.1", "10000", "100"),
                compra("0.2", "18000", "200"));

        decimal("0.3", resumo.totalBTC());
        decimal("28300", resumo.investimentoTotal());
        decimal("1700", resumo.lucroPrejuizo());
    }

    @Test
    void descontaTaxaDeVendaNaReceitaSemRepetirTaxaDeCompra() {
        var resumo = analisar("120000",
                compra("1", "100000", "1000"),
                transacao(TransactionType.VENDA, "0.4", "50000", "500"));

        decimal("0.6", resumo.totalBTC());
        decimal("72000", resumo.valorAtual());
        decimal("20500", resumo.lucroPrejuizo());
    }

    @Test
    void calculaResultadoAposVendaTotal() {
        var resumo = analisar("120000",
                compra("1", "100000", "1000"),
                transacao(TransactionType.VENDA, "1", "110000", "500"));

        decimal("0", resumo.totalBTC());
        decimal("0", resumo.valorAtual());
        decimal("8500", resumo.lucroPrejuizo());
    }

    @Test
    void preservaValorConhecidoQuandoTaxaDeCompraNaoFoiInformada() {
        var resumo = analisar("100000", compra("1", "90000", null));

        decimal("90000", resumo.investimentoTotal());
        decimal("10000", resumo.lucroPrejuizo());
    }

    @Test
    void aceitaVendaSemTaxaAdicionalInformada() {
        var resumo = analisar("100000",
                compra("1", "90000", null),
                transacao(TransactionType.VENDA, "0.5", "50000", null));

        decimal("0.5", resumo.totalBTC());
        decimal("10000", resumo.lucroPrejuizo());
    }

    @Test
    void trataTaxaEmBtcEDespesaAdicionalEmReaisComoUnidadesDistintas() {
        // Contrato legado: quantidadeBTC reduz a posição; taxas é despesa adicional BRL.
        var resumo = analisar("100000",
                compra("1", "100000", "1000"),
                transacao(TransactionType.TAXA_TRANSFERENCIA, "0.001", "0", "20"));

        decimal("0.999", resumo.totalBTC());
        decimal("99900", resumo.valorAtual());
        decimal("-1120", resumo.lucroPrejuizo());
    }

    @Test
    void preservaResultadoQuandoNaoHaTaxas() {
        var resumo = analisar("100000", compra("1", "90000", "0"));

        decimal("10000", resumo.lucroPrejuizo());
    }

    private AnalisadorPortfolio.ResumoPortfolio analisar(String preco, Transacao... transacoes) {
        return analisador.analisarPortfolio(List.of(transacoes), new BigDecimal(preco));
    }

    private Transacao compra(String btc, String brl, String taxa) {
        return transacao(TransactionType.COMPRA, btc, brl, taxa);
    }

    private Transacao transacao(TransactionType tipo, String btc, String brl, String taxa) {
        return new Transacao(tipo, new BigDecimal(btc), new BigDecimal(brl),
                taxa == null ? null : new BigDecimal(taxa),
                LocalDateTime.of(2025, 1, 1, 12, 0), "Fixture sintética", "teste.csv");
    }

    private void decimal(String esperado, BigDecimal valor) {
        assertEquals(0, new BigDecimal(esperado).compareTo(valor),
                () -> "Esperado " + esperado + ", obtido " + valor);
    }
}
