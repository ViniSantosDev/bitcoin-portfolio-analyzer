package br.com.vinisantosdev.resource;


import br.com.vinisantosdev.model.Transacao;
import br.com.vinisantosdev.service.AnalisadorPortfolio;
import br.com.vinisantosdev.service.PortfolioService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PortfolioController {

    private final PortfolioService portfolioService;

    public PortfolioController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @PostMapping("/processar")
    public Map<String, Object> processarCSV(@RequestHeader String caminhoPasta) {
        try {
          //  portfolioService.limparTransacoes();
            portfolioService.processarArquivos(caminhoPasta);

            AnalisadorPortfolio.ResumoPortfolio resumo = portfolioService.getResumoPortfolio();
            List<Transacao> transacoes = portfolioService.getTodasTransacoes();

            return Map.of(
                    "sucesso", true,
                    "mensagem", "Arquivos processados com sucesso!",
                    "transacoesProcessadas", transacoes.size(),
                    "resumo", Map.of(
                            "totalBTC", resumo.totalBTC(),
                            "investimentoTotal", resumo.investimentoTotal(),
                            "precoMedio", resumo.precoMedio(),
                            "precoAtualBTC", resumo.precoAtualBTC(),
                            "valorAtual", resumo.valorAtual(),
                            "lucroPrejuizo", resumo.lucroPrejuizo(),
                            "percentualRentabilidade", resumo.percentualRentabilidade(),
                            "lucro", resumo.isLucro()
                    ),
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