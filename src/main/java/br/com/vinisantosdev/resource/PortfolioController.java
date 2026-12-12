package br.com.vinisantosdev.resource;

import br.com.vinisantosdev.model.CotacaoBitcoin;
import br.com.vinisantosdev.model.Importacao.*;
import br.com.vinisantosdev.service.PortfolioService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@RestController
@RequestMapping("/api")
public class PortfolioController {
    private final PortfolioService service;
    public PortfolioController(PortfolioService service) { this.service = service; }
    public record CriarPortfolio(String nome) {}

    @GetMapping("/cotacao/atual")
    public ResponseEntity<CotacaoBitcoin> cotacaoAtual() {
        var quote = service.getCotacaoAtual();
        return ResponseEntity.status(quote.disponivel() ? 200 : 503).cacheControl(CacheControl.noStore()).body(quote);
    }

    @PostMapping("/processar")
    public void legadoRemovido() {
        throw new ApiException(410, "ENDPOINT_REMOVIDO", "Use a prévia multipart de importação de um portfólio. A leitura de pastas do servidor foi removida.");
    }

    @PostMapping("/portfolios")
    @ResponseStatus(HttpStatus.CREATED)
    public Portfolio criar(@RequestBody CriarPortfolio request) { return service.criar(request.nome()); }

    @GetMapping("/portfolios/{id}")
    public Portfolio consultar(@PathVariable UUID id) { return service.consultar(id); }

    @DeleteMapping("/portfolios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable UUID id) { service.excluir(id); }

    @PostMapping(value = "/portfolios/{id}/importacoes/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Preview preparar(@PathVariable UUID id, @RequestPart("files") List<MultipartFile> files) {
        return service.preparar(id, files);
    }

    @PostMapping("/portfolios/{id}/importacoes/{previa}/confirmar")
    public Confirmacao confirmar(@PathVariable UUID id, @PathVariable UUID previa) {
        return service.confirmar(id, previa);
    }

    @GetMapping("/portfolios/{id}/resumo")
    public Map<String, Object> resumo(@PathVariable UUID id) {
        var analysis = service.getAnalisePortfolio(id);
        var s = analysis.resumo();
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("totalBTC", s.totalBTC());
        fields.put("investimentoTotal", s.investimentoTotal());
        fields.put("precoMedio", s.precoMedio());
        fields.put("precoAtualBTC", s.precoAtualBTC());
        fields.put("valorAtual", s.valorAtual());
        fields.put("lucroPrejuizo", s.lucroPrejuizo());
        fields.put("percentualRentabilidade", s.percentualRentabilidade());
        fields.put("avaliacaoDisponivel", s.isAvaliacaoDisponivel());
        fields.put("lucro", s.isAvaliacaoDisponivel() ? s.isLucro() : null);
        return Map.of("portfolioId", id, "versao", analysis.versao(), "resumo", fields,
                "cotacao", analysis.cotacao(), "avisos", analysis.avisos());
    }
}
