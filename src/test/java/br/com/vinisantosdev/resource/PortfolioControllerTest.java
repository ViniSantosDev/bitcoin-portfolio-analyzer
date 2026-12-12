package br.com.vinisantosdev.resource;

import br.com.vinisantosdev.enums.TransactionType;
import br.com.vinisantosdev.model.CotacaoBitcoin;
import br.com.vinisantosdev.model.CotacaoBitcoin.Estado;
import br.com.vinisantosdev.model.CotacaoBitcoin.Falha;
import br.com.vinisantosdev.model.Transacao;
import br.com.vinisantosdev.service.AnalisadorPortfolio;
import br.com.vinisantosdev.service.PortfolioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PortfolioControllerTest {
    private final PortfolioService service = mock(PortfolioService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new PortfolioController(service)).build();
    }

    @Test
    void cotacaoIndisponivelRetorna503SemPrecoInventado() throws Exception {
        when(service.getCotacaoAtual()).thenReturn(cotacao(Estado.INDISPONIVEL));
        mvc.perform(get("/api/cotacao/atual"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.preco").value(nullValue()))
                .andExpect(jsonPath("$.estado").value("INDISPONIVEL"))
                .andExpect(jsonPath("$.moeda").value("BRL"))
                .andExpect(jsonPath("$.erroAtualizacao").value("TIMEOUT"));
    }

    @Test
    void cacheAntigoUtilizavelRetornaIdadeEEstadoSemMascarar() throws Exception {
        when(service.getCotacaoAtual()).thenReturn(cotacao(Estado.DESATUALIZADA));
        mvc.perform(get("/api/cotacao/atual"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preco").value(300000))
                .andExpect(jsonPath("$.idadeSegundos").value(90))
                .andExpect(jsonPath("$.estado").value("DESATUALIZADA"))
                .andExpect(jsonPath("$.fonte").value("Fixture de mercado"));
    }

    @Test
    void processaSaldoMesmoSemAvaliacaoEmReais() throws Exception {
        var tx = new Transacao(TransactionType.COMPRA, new BigDecimal("0.2"),
                new BigDecimal("50000"), BigDecimal.ZERO,
                LocalDateTime.of(2025, 1, 1, 12, 0), "Fixture", "fixture.csv");
        var resumo = new AnalisadorPortfolio().analisarPortfolio(List.of(tx), null);
        when(service.getAnalisePortfolio()).thenReturn(new PortfolioService.AnalisePortfolio(resumo, cotacao(Estado.INDISPONIVEL)));
        when(service.getTodasTransacoes()).thenReturn(List.of(tx));

        mvc.perform(post("/api/processar").header("caminhoPasta", "fixture"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sucesso").value(true))
                .andExpect(jsonPath("$.resumo.totalBTC").value(0.2))
                .andExpect(jsonPath("$.resumo.investimentoTotal").value(50000))
                .andExpect(jsonPath("$.resumo.avaliacaoDisponivel").value(false))
                .andExpect(jsonPath("$.resumo.precoAtualBTC").value(nullValue()))
                .andExpect(jsonPath("$.resumo.valorAtual").value(nullValue()))
                .andExpect(jsonPath("$.resumo.lucroPrejuizo").value(nullValue()))
                .andExpect(jsonPath("$.resumo.lucro").value(nullValue()))
                .andExpect(jsonPath("$.cotacao.estado").value("INDISPONIVEL"));
        verify(service, times(1)).getAnalisePortfolio();
        verify(service, never()).getCotacaoAtual();
    }

    private CotacaoBitcoin cotacao(Estado estado) {
        Instant now = Instant.parse("2025-01-10T12:00:00Z");
        return new CotacaoBitcoin(estado == Estado.INDISPONIVEL ? null : new BigDecimal("300000"),
                "BRL", "Fixture de mercado", now.minusSeconds(90), now.minusSeconds(90), now,
                90L, estado, Falha.TIMEOUT);
    }
}
