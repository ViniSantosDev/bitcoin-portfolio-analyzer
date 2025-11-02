package br.com.vinisantosdev.service;

import br.com.vinisantosdev.enums.TransactionType;
import br.com.vinisantosdev.model.Transacao;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class MercadoBitcoinCSVParser {

    public List<Transacao> parseCSV(File csvFile) {
        List<Transacao> transacoes = new ArrayList<>();
        Map<String, List<String[]>> ordensAgrupadas = new HashMap<>();

        System.out.println("🔍 Processando CSV: " + csvFile.getAbsolutePath());

        try (BufferedReader br = new BufferedReader(new FileReader(csvFile))) {
            String linha;
            boolean primeiraLinha = true;
            int linhaCount = 0;

            // Ler todas as linhas
            while ((linha = br.readLine()) != null) {
                linhaCount++;
                if (primeiraLinha) {
                    System.out.println("📝 Cabeçalho: " + linha);
                    primeiraLinha = false;
                    continue;
                }

                String[] campos = linha.split(",");
                if (campos.length >= 5) {
                    String timestamp = campos[0].trim();
                    ordensAgrupadas
                            .computeIfAbsent(timestamp, k -> new ArrayList<>())
                            .add(campos);
                }
            }

            System.out.println("📊 Total de linhas lidas: " + linhaCount);
            System.out.println("🕒 Ordens agrupadas: " + ordensAgrupadas.size());

            // Processar cada ordem
            for (List<String[]> linhasOrdem : ordensAgrupadas.values()) {
                Transacao transacao = processarOrdemAgrupada(linhasOrdem, csvFile.getName());
                if (transacao != null) {
                    transacoes.add(transacao);
                }
            }

            System.out.println("✅ Transações criadas: " + transacoes.size());

        } catch (Exception e) {
            System.err.println("❌ Erro no CSV: " + e.getMessage());
            e.printStackTrace();
        }

        return transacoes;
    }

    private Transacao processarOrdemAgrupada(List<String[]> linhasOrdem, String arquivoOrigem) {
        try {
            BigDecimal quantidadeBTC = BigDecimal.ZERO;
            BigDecimal valorBRL = BigDecimal.ZERO;
            LocalDateTime data = null;
            TransactionType tipo = null;

            for (String[] campos : linhasOrdem) {
                String dataStr = campos[0].trim();
                String categoria = campos[1].trim();
                String moeda = campos[2].trim();
                String quantidadeStr = campos[3].trim();

                System.out.println("📋 Linha: " + String.join(" | ", campos));

                BigDecimal quantidade = parseDecimal(quantidadeStr);

                if (data == null) {
                    data = parseData(dataStr);
                }

                if (moeda.equals("BTC")) {
                    quantidadeBTC = quantidade.abs();
                    tipo = quantidade.compareTo(BigDecimal.ZERO) > 0 ?
                            TransactionType.COMPRA : TransactionType.VENDA;
                    System.out.println("💰 BTC: " + quantidadeBTC + " | Tipo: " + tipo);
                } else if (moeda.equals("BRL")) {
                    valorBRL = quantidade.abs();
                    System.out.println("💵 BRL: " + valorBRL);
                }
            }

            // Só cria transação se tiver ambos BTC e BRL
            if (tipo != null &&
                    quantidadeBTC.compareTo(BigDecimal.ZERO) > 0 &&
                    valorBRL.compareTo(BigDecimal.ZERO) > 0) {

                BigDecimal taxas = valorBRL.multiply(new BigDecimal("0.005")); // 0.5% de taxa

                Transacao transacao = new Transacao(
                        tipo,
                        quantidadeBTC,
                        valorBRL,
                        taxas,
                        data,
                        (tipo == TransactionType.COMPRA ? "Compra" : "Venda") + " de BTC",
                        arquivoOrigem
                );

                System.out.println("🎯 Transação criada: " +
                        (tipo == TransactionType.COMPRA ? "COMPRA" : "VENDA") +
                        " | BTC: " + quantidadeBTC +
                        " | BRL: " + valorBRL +
                        " | Preço: " + transacao.getPrecoUnitario());

                return transacao;
            } else {
                System.out.println("⏭️  Ordem ignorada - dados incompletos");
            }

        } catch (Exception e) {
            System.err.println("❌ Erro na ordem: " + e.getMessage());
        }

        return null;
    }

    private LocalDateTime parseData(String dataStr) {
        try {
            // Remove microssegundos
            if (dataStr.contains(".")) {
                dataStr = dataStr.substring(0, dataStr.indexOf('.'));
            }
            return LocalDateTime.parse(dataStr,
                    java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            System.err.println("❌ Data inválida: " + dataStr);
            return LocalDateTime.now();
        }
    }

    private BigDecimal parseDecimal(String decimalStr) {
        try {
            return new BigDecimal(decimalStr.trim());
        } catch (Exception e) {
            System.err.println("❌ Decimal inválido: " + decimalStr);
            return BigDecimal.ZERO;
        }
    }
}