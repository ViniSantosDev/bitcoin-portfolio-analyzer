package br.com.vinisantosdev.service;

import br.com.vinisantosdev.model.Importacao.*;
import br.com.vinisantosdev.resource.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SafeImportTest {
    private final MutableClock clock = new MutableClock();
    private PortfolioStore store;
    private PortfolioService service;
    private UUID a, b;

    @BeforeEach
    void setup() {
        store = new PortfolioStore(clock);
        service = new PortfolioService(new MercadoBitcoinCSVParser(), store, new AnalisadorPortfolio(), mock(BitcoinPriceService.class));
        a = store.criar("Portfolio A").id();
        b = store.criar("Portfolio B").id();
    }

    @Test
    void previaNaoAlteraSaldoEConfirmacaoEhIdempotente() {
        var preview = service.preparar(a, List.of(csv("extrato.csv", csvBody("0.01", "-1000"))));
        assertTrue(store.consultar(a).transacoes().isEmpty());
        assertFalse(preview.avisos().isEmpty());
        assertEquals(1, preview.transacoes().size());
        var first = service.confirmar(a, preview.id());
        assertEquals(first, service.confirmar(a, preview.id()));
        assertEquals(1, store.consultar(a).transacoes().size());
        assertTrue(store.consultar(b).transacoes().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> preview.transacoes().clear());
        assertThrows(UnsupportedOperationException.class, () -> store.consultar(a).transacoes().clear());
    }

    @Test
    void naoConfirmaPreviaDeOutroPortfolio() {
        var preview = service.preparar(a, List.of(csv("extrato.csv", csvBody("0.01", "-1000"))));
        assertEquals(404, assertThrows(ApiException.class, () -> service.confirmar(b, preview.id())).getStatus());
        assertTrue(store.consultar(a).transacoes().isEmpty());
        assertTrue(store.consultar(b).transacoes().isEmpty());
    }

    @Test
    void repetirArquivoEmNovaPreviaNaoDuplicaLote() {
        var file = csv("extrato.csv", csvBody("0.01", "-1000"));
        service.confirmar(a, service.preparar(a, List.of(file)).id());
        var repeated = service.preparar(a, List.of(file));
        assertEquals("ARQUIVO_JA_IMPORTADO", assertThrows(ApiException.class,
                () -> service.confirmar(a, repeated.id())).getCodigo());
        assertEquals(1, store.consultar(a).transacoes().size());
        // O mesmo arquivo em outro portfólio é independente.
        service.confirmar(b, service.preparar(b, List.of(file)).id());
        assertEquals(1, store.consultar(b).transacoes().size());
    }

    @Test
    void falhaEmUmArquivoNaoImportaParteDoLote() {
        assertThrows(ApiException.class, () -> service.preparar(a, List.of(
                csv("ok.csv", csvBody("0.01", "-1000")), csv("invalido.csv", "qualquer texto"))));
        assertTrue(store.consultar(a).transacoes().isEmpty());
        assertEquals(0, store.consultar(a).versao());
    }

    @Test
    void rejeitaArquivoDuplicadoDentroDoMesmoLote() {
        var first = csv("um.csv", csvBody("0.01", "-1000"));
        var second = csv("dois.csv", csvBody("0.01", "-1000"));
        assertEquals("ARQUIVOS_DUPLICADOS", assertThrows(ApiException.class,
                () -> service.preparar(a, List.of(first, second))).getCodigo());
    }

    @Test
    void limitesDeQuantidadeETamanhoNaoDependemSoDosMetadados() throws Exception {
        var file = csv("ok.csv", csvBody("0.01", "-1000"));
        assertEquals(400, assertThrows(ApiException.class, () -> service.preparar(a, List.of(file, file, file, file))).getStatus());
        var spoof = mock(MultipartFile.class);
        when(spoof.getOriginalFilename()).thenReturn("extrato.csv");
        when(spoof.getSize()).thenReturn(1L);
        when(spoof.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[PortfolioService.MAX_FILE_BYTES + 1]));
        assertEquals(413, assertThrows(ApiException.class, () -> service.preparar(a, List.of(spoof))).getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"../dados.csv", "..\\dados.csv", "/etc/segredo.csv", "C:\\dados.csv", "extrato.zip", "extrato.csv.exe", "extrato\n.csv"})
    void rejeitaNomeInseguroSemMostrarCaminho(String name) {
        var e = assertThrows(ApiException.class, () -> service.preparar(a, List.of(csv(name, csvBody("0.01", "-1000")))));
        assertEquals(400, e.getStatus());
        assertFalse(e.getMessage().contains(name));
    }

    @Test
    void rejeitaZipDisfarcadoUtf8InvalidoEArquivoVazio() {
        assertThrows(ApiException.class, () -> service.preparar(a, List.of(new MockMultipartFile("files", "dados.csv", "text/csv", new byte[]{80,75,3,4,0,0}))));
        assertThrows(ApiException.class, () -> service.preparar(a, List.of(new MockMultipartFile("files", "dados.csv", "text/csv", new byte[]{(byte)0xC3,0x28}))));
        assertThrows(ApiException.class, () -> service.preparar(a, List.of(csv("dados.csv", ""))));
        assertEquals(415, assertThrows(ApiException.class, () -> service.preparar(a,
                List.of(new MockMultipartFile("files", "dados.csv", "application/zip", new byte[]{80,75,3,4})))).getStatus());
    }

    @Test
    void erroDeLeituraNaoRevelaMensagemDoSistema() throws Exception {
        var file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("dados.csv");
        when(file.getInputStream()).thenThrow(new IOException("/pasta/privada/extrato-real.csv"));
        var e = assertThrows(ApiException.class, () -> service.preparar(a, List.of(file)));
        assertFalse(e.getMessage().contains("privada"));
    }

    @Test
    void previaExpiraENaoPodeConfirmarEstadoAntigo() {
        var old = service.preparar(a, List.of(csv("a.csv", csvBody("0.01", "-1000"))));
        var other = service.preparar(a, List.of(csv("b.csv", csvBody("0.02", "-2000"))));
        service.confirmar(a, other.id());
        assertEquals("PREVIA_DESATUALIZADA", assertThrows(ApiException.class,
                () -> service.confirmar(a, old.id())).getCodigo());
        var expiring = service.preparar(b, List.of(csv("a.csv", csvBody("0.01", "-1000"))));
        clock.advance(600);
        assertEquals(410, assertThrows(ApiException.class, () -> service.confirmar(b, expiring.id())).getStatus());
    }

    @Test
    void confirmacoesConcorrentesDoMesmoLoteAdicionamUmaVez() throws Exception {
        var preview = service.preparar(a, List.of(csv("a.csv", csvBody("0.01", "-1000"))));
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Confirmacao>> jobs = new ArrayList<>();
            for (int i = 0; i < 16; i++) jobs.add(() -> service.confirmar(a, preview.id()));
            for (var result : executor.invokeAll(jobs)) assertEquals(1, result.get().total());
            assertEquals(1, store.consultar(a).transacoes().size());
            assertEquals(1, store.consultar(a).versao());
        } finally { executor.shutdownNow(); }
    }

    @Test
    void duasImportacoesConcorrentesFicamEmSeusPortfolios() throws Exception {
        var pa = service.preparar(a, List.of(csv("a.csv", csvBody("0.01", "-1000"))));
        var pb = service.preparar(b, List.of(csv("b.csv", csvBody("0.02", "-2000"))));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var futures = executor.invokeAll(List.<Callable<Confirmacao>>of(
                    () -> service.confirmar(a, pa.id()), () -> service.confirmar(b, pb.id())));
            for (var f : futures) f.get();
            assertEquals(pa.transacoes(), store.consultar(a).transacoes());
            assertEquals(pb.transacoes(), store.consultar(b).transacoes());
        } finally { executor.shutdownNow(); }
    }

    @Test
    void limiteDePreviasImpedeRetencaoIlimitada() {
        for (int i = 0; i < 3; i++) service.preparar(a, List.of(csv("a.csv", csvBody("0.01", "-1000"))));
        assertEquals("LIMITE_PREVIAS", assertThrows(ApiException.class,
                () -> service.preparar(a, List.of(csv("a.csv", csvBody("0.01", "-1000"))))).getCodigo());
        clock.advance(601);
        assertNotNull(service.preparar(a, List.of(csv("a.csv", csvBody("0.01", "-1000")))));
    }

    private MockMultipartFile csv(String name, String text) {
        return new MockMultipartFile("files", name, "text/csv", text.getBytes(StandardCharsets.UTF_8));
    }
    private String csvBody(String btc, String brl) {
        return "data,categoria,moeda,quantidade,saldo\n2025-01-01 12:00:00,negociacao,BTC," + btc + ",0\n2025-01-01 12:00:00,negociacao,BRL," + brl + ",0\n";
    }
    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2025-01-01T12:00:00Z");
        void advance(long seconds) { now = now.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }
}
