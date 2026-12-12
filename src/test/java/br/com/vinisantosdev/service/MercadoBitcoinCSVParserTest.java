package br.com.vinisantosdev.service;

import br.com.vinisantosdev.resource.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.io.StringReader;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class MercadoBitcoinCSVParserTest {
    private final MercadoBitcoinCSVParser parser = new MercadoBitcoinCSVParser();

    @Test
    void aceitaBomAspasSeparadorPontoEVirgulaEDecimalBrasileiro() {
        var text = "\uFEFFdata;categoria;moeda;quantidade;saldo\n2025-01-01 12:00:00;\"negociacao\";BTC;0,01;0\n2025-01-01 12:00:00;negociacao;BRL;-1000,50;0\n";
        var result = parser.parseCSV(new StringReader(text), "teste.csv");
        assertEquals(1, result.size());
        assertEquals(0, result.get(0).getQuantidadeBTC().compareTo(new BigDecimal("0.01")));
        assertEquals(0, result.get(0).getValorBRL().compareTo(new BigDecimal("1000.50")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2025-02-30 12:00:00", "ontem", "2025-01-01", "2025-01-01 25:00:00"})
    void dataInvalidaNaoViraHoje(String date) {
        var text = "data,categoria,moeda,quantidade,saldo\n" + date + ",negociacao,BTC,0.01,0\n";
        assertEquals(422, assertThrows(ApiException.class, () -> parser.parseCSV(new StringReader(text), "teste.csv")).getStatus());
    }

    @Test
    void naoIgnoraOperacaoIncompletaNemFundeOrdensAmbiguas() {
        String prefix = "data,categoria,moeda,quantidade,saldo\n2025-01-01 12:00:00,negociacao,BTC,0.01,0\n";
        assertThrows(ApiException.class, () -> parser.parseCSV(new StringReader(prefix), "teste.csv"));
        String duplicate = prefix + "2025-01-01 12:00:00,negociacao,BTC,0.02,0\n";
        assertEquals("CSV_AMBIGUO", assertThrows(ApiException.class,
                () -> parser.parseCSV(new StringReader(duplicate), "teste.csv")).getCodigo());
    }

    @Test
    void rejeitaQuantidadeInvalidaEExcessoDeLinhas() {
        var header = "data,categoria,moeda,quantidade,saldo\n";
        for (String amount : new String[]{"NaN", "1e1000", "0", "0.000000001"}) {
            var line = "2025-01-01 12:00:00,negociacao,BTC," + amount + ",0\n";
            assertThrows(ApiException.class, () -> parser.parseCSV(new StringReader(header + line), "teste.csv"));
        }
        assertThrows(ApiException.class, () -> parser.parseCSV(new StringReader(header + "\n".repeat(2001)), "teste.csv"));
    }

    @Test
    void recebimentoDeOrigemDesconhecidaNaoViraCompra() {
        String text = "data,categoria,moeda,quantidade,saldo\n2025-01-01 12:00:00,deposito,BTC,0.01,0\n2025-01-01 12:00:00,taxa,BRL,-10,0\n";
        assertThrows(ApiException.class, () -> parser.parseCSV(new StringReader(text), "teste.csv"));
    }
}
