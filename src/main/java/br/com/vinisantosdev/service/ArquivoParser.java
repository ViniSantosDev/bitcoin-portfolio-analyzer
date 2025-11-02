package br.com.vinisantosdev.service;

import br.com.vinisantosdev.model.Transacao;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;

@Service
public class ArquivoParser {
    
    private final MercadoBitcoinCSVParser csvParser;
    
    public ArquivoParser(MercadoBitcoinCSVParser csvParser) {
        this.csvParser = csvParser;
    }
    
    public List<Transacao> parseArquivo(File arquivo) {
        String nomeArquivo = arquivo.getName().toLowerCase();
        
        if (nomeArquivo.endsWith(".csv")) {
            System.out.println("📄 Detectado arquivo CSV: " + arquivo.getName());
            return csvParser.parseCSV(arquivo);
        } else if (nomeArquivo.endsWith(".pdf")) {
            System.out.println("📄 Detectado arquivo PDF: " + arquivo.getName());
            // Se quiser adicionar PDF depois, é só implementar aqui
            return List.of();
        } else {
            System.out.println("❌ Formato não suportado: " + arquivo.getName());
            return List.of();
        }
    }
}