package br.com.vinisantosdev.service;

import br.com.vinisantosdev.enums.TransactionType;
import br.com.vinisantosdev.model.Transacao;
import br.com.vinisantosdev.resource.ApiException;
import org.springframework.stereotype.Service;
import java.io.*;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.DateTimeException;
import java.util.*;

/** Adaptador limitado a operações BTC/BRL pareadas. Outros formatos ficam na issue #10. */
@Service
public class MercadoBitcoinCSVParser {
    public List<Transacao> parseCSV(Reader source, String nome) {
        Map<LocalDateTime, Map<String, BigDecimal>> groups = new LinkedHashMap<>();
        try {
            BufferedReader reader = new BufferedReader(source);
            String header = reader.readLine();
            if (header == null || header.length() > 4096) throw invalido();
            if (header.startsWith("\uFEFF")) header = header.substring(1);
            char separator = header.contains(";") ? ';' : ',';
            List<String> columns = fields(header, separator).stream().map(this::normalize).toList();
            if (columns.size() != 5 || !Set.of("data", "timestamp", "date").contains(columns.get(0))
                    || !Set.of("categoria", "tipo", "category").contains(columns.get(1))
                    || !Set.of("moeda", "currency").contains(columns.get(2))
                    || !Set.of("quantidade", "amount").contains(columns.get(3))
                    || !Set.of("saldo", "balance").contains(columns.get(4))) throw invalido();
            String line;
            int count = 0;
            while ((line = reader.readLine()) != null) {
                if (++count > 2000 || line.length() > 4096) throw invalido();
                if (line.isBlank()) continue;
                var f = fields(line, separator);
                if (f.size() != 5) throw invalido();
                if (!Set.of("negociacao", "trade", "compra", "venda").contains(normalize(f.get(1)))) throw invalido();
                LocalDateTime date = LocalDateTime.parse(f.get(0).replace(' ', 'T'));
                String currency = f.get(2).toUpperCase(Locale.ROOT);
                if (!Set.of("BTC", "BRL").contains(currency)
                        || !f.get(3).matches("[+-]?[0-9]{1,16}(?:[.,][0-9]{1,8})?")) throw invalido();
                BigDecimal amount = new BigDecimal(f.get(3).replace(',', '.'));
                if (amount.signum() == 0) throw invalido();
                var group = groups.computeIfAbsent(date, ignored -> new HashMap<>());
                if (group.putIfAbsent(currency, amount) != null) {
                    throw new ApiException(422, "CSV_AMBIGUO", "Há operações sem identificação suficiente para separar ordens. Nenhuma linha foi importada.");
                }
            }
            List<Transacao> result = new ArrayList<>();
            for (var entry : groups.entrySet()) {
                var group = entry.getValue();
                if (group.size() != 2 || group.get("BTC").signum() == group.get("BRL").signum()) throw invalido();
                BigDecimal btc = group.get("BTC"), brl = group.get("BRL").abs();
                TransactionType type = btc.signum() > 0 ? TransactionType.COMPRA : TransactionType.VENDA;
                // Estimativa legada preservada, explicitamente avisada na prévia e no portfólio.
                result.add(new Transacao(type, btc.abs(), brl, brl.multiply(new BigDecimal("0.005")),
                        entry.getKey(), type == TransactionType.COMPRA ? "Compra de BTC" : "Venda de BTC", nome));
            }
            return List.copyOf(result);
        } catch (IOException | IllegalArgumentException | DateTimeException e) {
            throw invalido();
        }
    }

    private List<String> fields(String line, char separator) {
        List<String> result = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false, closed = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') { field.append('"'); i++; }
                    else { quoted = false; closed = true; }
                } else field.append(c);
            } else if (c == separator) {
                result.add(field.toString().strip()); field.setLength(0); closed = false;
            } else if (c == '"') {
                if (!field.isEmpty() || closed) throw invalido();
                quoted = true;
            } else {
                if (closed && !Character.isWhitespace(c)) throw invalido();
                field.append(c);
            }
            if (field.length() > 256) throw invalido();
        }
        if (quoted) throw invalido();
        result.add(field.toString().strip());
        return result;
    }
    private String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
    private ApiException invalido() {
        return new ApiException(422, "CSV_INCOMPATIVEL", "CSV inválido ou incompatível com o formato BTC/BRL suportado. Nenhuma linha foi importada.");
    }
}
