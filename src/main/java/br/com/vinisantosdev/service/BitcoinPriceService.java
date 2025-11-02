// src/main/java/com/bitfolio/application/services/BitcoinPriceService.java
package br.com.vinisantosdev.service.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@Service
public class BitcoinPriceService {

    private static final String API_URL = "https://www.mercadobitcoin.net/api/BTC/ticker/";

    public BigDecimal getPrecoAtualBitcoin() {
        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                // Fallback para um preço padrão se a API falhar
                return new BigDecimal("200000");
            }

            JsonNode jsonNode = new ObjectMapper().readTree(response.body());
            String price = jsonNode.get("ticker").get("last").asText();

            return new BigDecimal(price);

        } catch (Exception e) {
            System.err.println("⚠️  Erro ao buscar preço do Bitcoin, usando valor padrão: " + e.getMessage());
            return new BigDecimal("200000"); // Fallback
        }
    }
}