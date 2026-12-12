package br.com.vinisantosdev.service;

import br.com.vinisantosdev.model.Transacao;
import br.com.vinisantosdev.model.CotacaoBitcoin;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Service
public class PortfolioService {

    private final ArquivoParser arquivoParser;
    private final AnalisadorPortfolio analisadorPortfolio;
    private final BitcoinPriceService bitcoinPriceService;

    private List<Transacao> todasTransacoes = new ArrayList<>();

    public PortfolioService(ArquivoParser arquivoParser,
                            AnalisadorPortfolio analisadorPortfolio,
                            BitcoinPriceService bitcoinPriceService) {
        this.arquivoParser = arquivoParser;
        this.analisadorPortfolio = analisadorPortfolio;
        this.bitcoinPriceService = bitcoinPriceService;
    }

    public void processarArquivos(String caminhoPasta) throws IOException {
       // validarPasta(caminhoPasta);

        File[] arquivos = listarArquivosValidos(caminhoPasta);
        processarTodosArquivos(arquivos);

        logResumoProcessamento();
    }

    private void validarPasta(String caminhoPasta) {
        File pasta = new File(caminhoPasta);

        if (!pasta.exists()) {
            throw new IllegalArgumentException("Pasta não encontrada: " + caminhoPasta);
        }

        if (!pasta.isDirectory()) {
            throw new IllegalArgumentException("Caminho não é uma pasta: " + caminhoPasta);
        }
    }

    private File[] listarArquivosValidos(String caminhoPasta) {
        File pasta = new File(caminhoPasta);

        File[] arquivos = pasta.listFiles((dir, nome) ->
                nome.toLowerCase().endsWith(".csv"));

        if (arquivos == null || arquivos.length == 0) {
            throw new IllegalArgumentException("Nenhum arquivo CSV ou PDF encontrado na pasta: " + caminhoPasta);
        }

        System.out.println("📄 Encontrados " + arquivos.length + " arquivos na pasta: " + caminhoPasta);
        return arquivos;
    }

    private void processarTodosArquivos(File[] arquivos) {
        for (File arquivo : arquivos) {
            processarArquivo(arquivo);
        }
    }

    private void processarArquivo(File arquivo) {
        System.out.println("🔄 Processando: " + arquivo.getName());

        List<Transacao> transacoes = arquivoParser.parseArquivo(arquivo);
        todasTransacoes.addAll(transacoes);

        System.out.println("✅ " + transacoes.size() + " transações adicionadas de " + arquivo.getName());
    }

    private void logResumoProcessamento() {
        System.out.println("🎯 Total de transações processadas: " + todasTransacoes.size());

        if (!todasTransacoes.isEmpty()) {
            System.out.println("📋 Detalhes das transações:");
            todasTransacoes.forEach(this::logTransacao);
        }
    }

    private void logTransacao(Transacao transacao) {
        System.out.println("   ➡️ " + transacao.getTipo() +
                " | BTC: " + transacao.getQuantidadeBTC() +
                " | BRL: " + transacao.getValorBRL() +
                " | Preço: " + transacao.getPrecoUnitario());
    }

    public boolean temDados() {
        return !todasTransacoes.isEmpty();
    }

    public List<Transacao> getTodasTransacoes() {
        return new ArrayList<>(todasTransacoes); // Retorna cópia para evitar modificações externas
    }

    public void limparTransacoes() {
        System.out.println("🧹 Limpando " + todasTransacoes.size() + " transações...");
        todasTransacoes.clear();
    }

    public int getQuantidadeTransacoes() {
        return todasTransacoes.size();
    }

    public AnalisadorPortfolio.ResumoPortfolio getResumoPortfolio() {
        return getAnalisePortfolio().resumo();
    }

    public CotacaoBitcoin getCotacaoAtual() {
        return bitcoinPriceService.getCotacaoAtual();
    }

    public AnalisePortfolio getAnalisePortfolio() {
        if (!temDados()) {
            throw new IllegalStateException("Nenhuma transação carregada. Processe os arquivos primeiro.");
        }

        var cotacao = getCotacaoAtual();
        return new AnalisePortfolio(analisadorPortfolio.analisarPortfolio(todasTransacoes, cotacao.preco()), cotacao);
    }

    public record AnalisePortfolio(AnalisadorPortfolio.ResumoPortfolio resumo, CotacaoBitcoin cotacao) {}
}
