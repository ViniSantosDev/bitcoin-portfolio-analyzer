package br.com.vinisantosdev.resource;

import br.com.vinisantosdev.config.LocalAccessFilter;
import br.com.vinisantosdev.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.UUID;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LocalImportApiTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        var store = new PortfolioStore(Clock.fixed(Instant.parse("2025-01-01T00:00:00Z"), ZoneOffset.UTC));
        var service = new PortfolioService(new MercadoBitcoinCSVParser(), store, new AnalisadorPortfolio(), mock(BitcoinPriceService.class));
        mvc = MockMvcBuilders.standaloneSetup(new PortfolioController(service))
                .setControllerAdvice(new ApiErrorHandler()).addFilters(new LocalAccessFilter(mapper, "local")).build();
    }

    @Test
    void fluxoHttpCompletoTemPreviaSeparadaEConfirmacaoPorPortfolio() throws Exception {
        var id = criar();
        var result = mvc.perform(multipart("/api/portfolios/{id}/importacoes/preview", id)
                .file(csv()).header("X-Portfolio-Request", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.transacoes", hasSize(1))).andReturn();
        var previewId = mapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get("/api/portfolios/{id}", id)).andExpect(jsonPath("$.transacoes", hasSize(0)));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/portfolios/{id}/importacoes/{preview}/confirmar", id, previewId)
                    .header("X-Portfolio-Request", "1")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        }
        mvc.perform(get("/api/portfolios/{id}", id)).andExpect(jsonPath("$.transacoes", hasSize(1)))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void caminhoPastaFoiDesativadoSemEcoarEntrada() throws Exception {
        mvc.perform(post("/api/processar").header("X-Portfolio-Request", "1").header("caminhoPasta", "/privado/segredo"))
                .andExpect(status().isGone()).andExpect(jsonPath("$.codigo").value("ENDPOINT_REMOVIDO"))
                .andExpect(content().string(not(containsString("segredo"))));
    }

    @Test
    void browserDeOutroSiteNaoPodeLerOuModificarDados() throws Exception {
        mvc.perform(get("/api/cotacao/atual").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/portfolios").contentType("application/json").content("{\"nome\":\"Teste\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/portfolios").header("X-Portfolio-Request", "1")
                .header("Origin", "http://localhost.evil.example").contentType("application/json").content("{\"nome\":\"Teste\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(options("/api/portfolios").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://localhost", "http://localhost:9999", "null", "http://user@localhost", "http://localhost/path"})
    void rejeitaOrigemComEsquemaPortaOuFormatoDiferentes(String origin) throws Exception {
        mvc.perform(get("/api/cotacao/atual").header("Origin", origin)).andExpect(status().isForbidden());
    }

    @Test
    void naoConfiaEmHostOuForwardedForParaAcessoRemoto() throws Exception {
        mvc.perform(get("/api/cotacao/atual").with(r -> { r.setRemoteAddr("203.0.113.10"); return r; })
                .header("X-Forwarded-For", "127.0.0.1")).andExpect(status().isForbidden());
        mvc.perform(get("/api/cotacao/atual").with(r -> { r.setServerName("evil.example"); return r; }))
                .andExpect(status().isForbidden());
    }

    @Test
    void permiteOrigemLocalExataERecusaModoHospedado() throws Exception {
        mvc.perform(post("/api/portfolios").header("X-Portfolio-Request", "1").header("Origin", "http://localhost")
                .contentType("application/json").content("{\"nome\":\"Teste\"}"))
                .andExpect(status().isCreated());
        assertThrows(IllegalStateException.class, () -> new LocalAccessFilter(mapper, "hosted"));
    }

    @Test
    void errosDeBindingNaoVazamValoresOuStacktrace() throws Exception {
        mvc.perform(get("/api/portfolios/segredo-invalido"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("REQUISICAO_INVALIDA"))
                .andExpect(content().string(not(containsString("segredo-invalido"))))
                .andExpect(content().string(not(containsString("Exception"))));
        mvc.perform(post("/api/portfolios").header("X-Portfolio-Request", "1").contentType("application/json").content("nao-json"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/portfolios/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void multipartAusenteNomeInseguroETamanhoExcessivoTemErrosEstruturados() throws Exception {
        var id = criar();
        mvc.perform(multipart("/api/portfolios/{id}/importacoes/preview", id).header("X-Portfolio-Request", "1"))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/portfolios/{id}/importacoes/preview", id)
                .file(new MockMultipartFile("files", "../privado.csv", "text/csv", csv().getBytes())).header("X-Portfolio-Request", "1"))
                .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("privado"))));
        mvc.perform(multipart("/api/portfolios/{id}/importacoes/preview", id)
                .file(new MockMultipartFile("files", "extrato.csv", "text/csv", new byte[PortfolioService.MAX_FILE_BYTES + 1])).header("X-Portfolio-Request", "1"))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.codigo").value("UPLOAD_MUITO_GRANDE"));
    }

    @Test
    void excecaoInesperadaNaoExibeCaminhoNemConteudoFinanceiro() throws Exception {
        var service = mock(PortfolioService.class);
        when(service.consultar(any())).thenThrow(new IllegalStateException("/privado/arquivo.csv saldo=9999"));
        var api = MockMvcBuilders.standaloneSetup(new PortfolioController(service)).setControllerAdvice(new ApiErrorHandler()).build();
        api.perform(get("/api/portfolios/{id}", UUID.randomUUID())).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERRO_INTERNO"))
                .andExpect(content().string(not(containsString("privado")))).andExpect(content().string(not(containsString("9999"))));
    }

    private String criar() throws Exception {
        var result = mvc.perform(post("/api/portfolios").header("X-Portfolio-Request", "1")
                .contentType("application/json").content("{\"nome\":\"Portfolio de teste\"}"))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }
    private MockMultipartFile csv() {
        var text = "data,categoria,moeda,quantidade,saldo\n2025-01-01 12:00:00,trade,BTC,0.01,0\n2025-01-01 12:00:00,trade,BRL,-1000,0\n";
        return new MockMultipartFile("files", "fixture.csv", "text/csv", text.getBytes(StandardCharsets.UTF_8));
    }
}
