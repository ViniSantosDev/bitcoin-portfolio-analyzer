package br.com.vinisantosdev.resource;


import br.com.vinisantosdev.model.Transacao;
import br.com.vinisantosdev.model.CotacaoBitcoin;
import br.com.vinisantosdev.service.AnalisadorPortfolio;
import br.com.vinisantosdev.service.PortfolioService;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

@RestController
@RequestMapping("/api")
public class PortfolioController {

    private final PortfolioService portfolioService;

    public PortfolioController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @GetMapping("/cotacao/atual")
    public ResponseEntity<CotacaoBitcoin> cotacaoAtual() {
        var cotacao = portfolioService.getCotacaoAtual();
        return ResponseEntity.status(cotacao.disponivel() ? 200 : 503)
                .cacheControl(CacheControl.noStore()).body(cotacao);
    }

    @PostMapping("/processar")
    public Map<String, Object> processarCSV(@RequestHeader String caminhoPasta) {
        try {
          //  portfolioService.limparTransacoes();
            portfolioService.processarArquivos(caminhoPasta);

            var analise = portfolioService.getAnalisePortfolio();
            AnalisadorPortfolio.ResumoPortfolio resumo = analise.resumo();
            List<Transacao> transacoes = portfolioService.getTodasTransacoes();

            // Map.of não aceita null: sem cotação, avaliação fica indisponível.
            Map<String, Object> resumoResponse = new LinkedHashMap<>();
            resumoResponse.put("totalBTC", resumo.totalBTC());
            resumoResponse.put("investimentoTotal", resumo.investimentoTotal());
            resumoResponse.put("precoMedio", resumo.precoMedio());
            resumoResponse.put("precoAtualBTC", resumo.precoAtualBTC());
            resumoResponse.put("valorAtual", resumo.valorAtual());
            resumoResponse.put("lucroPrejuizo", resumo.lucroPrejuizo());
            resumoResponse.put("percentualRentabilidade", resumo.percentualRentabilidade());
            resumoResponse.put("avaliacaoDisponivel", resumo.isAvaliacaoDisponivel());
            resumoResponse.put("lucro", resumo.isAvaliacaoDisponivel() ? resumo.isLucro() : null);

            return Map.of(
                    "sucesso", true,
                    "mensagem", "Arquivos processados com sucesso!",
                    "transacoesProcessadas", transacoes.size(),
                    "resumo", resumoResponse,
                    "cotacao", analise.cotacao(),
                    "transacoes", transacoes
            );

        } catch (Exception e) {
            return Map.of(
                    "sucesso", false,
                    "erro", e.getMessage()
            );
        }
    }
}
