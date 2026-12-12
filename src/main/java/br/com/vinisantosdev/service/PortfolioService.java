package br.com.vinisantosdev.service;

import br.com.vinisantosdev.model.CotacaoBitcoin;
import br.com.vinisantosdev.model.Importacao.*;
import br.com.vinisantosdev.resource.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Service
public class PortfolioService {
    public static final int MAX_FILE_BYTES = 1024 * 1024;
    public static final String AVISO_TAXAS = "O adaptador legado estima taxas adicionais de 0,5%. Confira o custo antes de confirmar. Importação completa de taxas reais está na issue #10.";
    private final MercadoBitcoinCSVParser parser;
    private final PortfolioStore store;
    private final AnalisadorPortfolio analisador;
    private final BitcoinPriceService price;

    public PortfolioService(MercadoBitcoinCSVParser parser, PortfolioStore store, AnalisadorPortfolio analisador, BitcoinPriceService price) {
        this.parser = parser; this.store = store; this.analisador = analisador; this.price = price;
    }
    public Portfolio criar(String nome) { return store.criar(nome); }
    public Portfolio consultar(UUID id) { return store.consultar(id); }
    public void excluir(UUID id) { store.excluir(id); }
    public Confirmacao confirmar(UUID id, UUID previa) { return store.confirmar(id, previa); }
    public CotacaoBitcoin getCotacaoAtual() { return price.getCotacaoAtual(); }

    public Preview preparar(UUID id, List<MultipartFile> files) {
        Portfolio portfolio = store.consultar(id);
        if (files == null || files.isEmpty() || files.size() > 3) {
            throw new ApiException(400, "QUANTIDADE_ARQUIVOS", "Envie entre um e três arquivos CSV.");
        }
        Set<String> hashes = new HashSet<>();
        List<Lancamento> txs = new ArrayList<>();
        for (MultipartFile file : files) {
            String name = file.getOriginalFilename();
            if (name == null || name.length() > 120 || name.contains("..")
                    || !name.matches("(?i)[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]*\\.csv")) {
                throw new ApiException(400, "NOME_ARQUIVO_INVALIDO", "Use um nome simples com extensão .csv.");
            }
            if (file.isEmpty()) throw new ApiException(400, "ARQUIVO_VAZIO", "O arquivo está vazio.");
            if (file.getSize() > MAX_FILE_BYTES) throw tamanho();
            String mime = file.getContentType();
            if (mime != null && !Set.of("text/csv", "text/plain", "application/csv", "application/vnd.ms-excel", "application/octet-stream")
                    .contains(mime.toLowerCase(Locale.ROOT).split(";")[0].strip())) {
                throw new ApiException(415, "FORMATO_NAO_SUPORTADO", "Envie CSV textual em UTF-8. Arquivos compactados não são aceitos.");
            }
            try (InputStream stream = file.getInputStream()) {
                byte[] bytes = stream.readNBytes(MAX_FILE_BYTES + 1);
                if (bytes.length > MAX_FILE_BYTES) throw tamanho();
                if (!hashes.add(hash(bytes))) throw new ApiException(400, "ARQUIVOS_DUPLICADOS", "O mesmo arquivo aparece mais de uma vez no lote.");
                String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
                if (text.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t')) {
                    throw new ApiException(415, "CONTEUDO_NAO_TEXTUAL", "O conteúdo deve ser CSV textual em UTF-8.");
                }
                parser.parseCSV(new StringReader(text), name).stream().map(Lancamento::de).forEach(txs::add);
                if (txs.size() > 1000) throw new ApiException(413, "LIMITE_LANCAMENTOS", "Limite de 1.000 lançamentos por lote excedido.");
            } catch (IOException e) {
                throw new ApiException(400, "LEITURA_UPLOAD_INVALIDA", "Não foi possível ler o CSV em UTF-8.");
            }
        }
        if (txs.isEmpty()) throw new ApiException(422, "CSV_SEM_TRANSACOES", "Nenhuma operação BTC/BRL foi encontrada.");
        return store.preparar(id, portfolio.versao(), txs, hashes, List.of(AVISO_TAXAS));
    }

    public AnalisePortfolio getAnalisePortfolio(UUID id) {
        Portfolio portfolio = store.consultar(id); // Snapshot único, sem lock durante HTTP de mercado.
        var cotacao = getCotacaoAtual();
        var resumo = analisador.analisarPortfolio(portfolio.transacoes().stream().map(Lancamento::transacao).toList(), cotacao.preco());
        return new AnalisePortfolio(id, portfolio.versao(), resumo, cotacao, portfolio.avisos());
    }
    public record AnalisePortfolio(UUID portfolioId, long versao, AnalisadorPortfolio.ResumoPortfolio resumo,
            CotacaoBitcoin cotacao, List<String> avisos) {}

    private String hash(byte[] data) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 indisponível."); }
    }
    private ApiException tamanho() { return new ApiException(413, "UPLOAD_MUITO_GRANDE", "Cada CSV deve ter no máximo 1 MiB."); }
}
