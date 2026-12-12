package br.com.vinisantosdev.resource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.util.LinkedMultiValueMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Usa Tomcat real: MockMvc não aplica os limites do multipart do servlet. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MultipartContainerTest {
    @Autowired private TestRestTemplate http;

    @Test
    void limiteDeArquivoEhAplicadoPeloContainerComErroSanitizado() {
        var headers = new HttpHeaders();
        headers.set("X-Portfolio-Request", "1");
        headers.setContentType(MediaType.APPLICATION_JSON);
        var created = http.postForEntity("/api/portfolios", new HttpEntity<>(Map.of("nome", "Fixture HTTP"), headers), Map.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        Object id = created.getBody().get("id");
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("files", new ByteArrayResource(new byte[1024 * 1024 + 1]) {
            @Override public String getFilename() { return "extrato.csv"; }
        });
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        var result = http.postForEntity("/api/portfolios/" + id + "/importacoes/preview", new HttpEntity<>(body, headers), Map.class);
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, result.getStatusCode());
        assertEquals("UPLOAD_MUITO_GRANDE", result.getBody().get("codigo"));
        assertFalse(result.getBody().containsKey("trace"));
        assertFalse(result.getBody().toString().contains("extrato.csv"));
    }

    @Test
    void erroDeMultipartSemBoundaryNaoRevelaDetalhesDoContainer() {
        var headers = new HttpHeaders();
        headers.set("X-Portfolio-Request", "1");
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        var result = http.postForEntity("/api/portfolios/00000000-0000-0000-0000-000000000000/importacoes/preview",
                new HttpEntity<>("nao-e-multipart", headers), Map.class);
        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals("REQUISICAO_INVALIDA", result.getBody().get("codigo"));
    }
}
