package br.com.vinisantosdev.config;

import br.com.vinisantosdev.resource.ApiErrorHandler.Erro;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.net.URI;
import java.util.Set;

/** Modo local de usuário único. UUID de portfólio não é uma credencial de acesso. */
@Component
@ConditionalOnProperty(name = "bitfolio.access.mode", havingValue = "local", matchIfMissing = true)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LocalAccessFilter extends OncePerRequestFilter {
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");
    private static final Set<String> HOSTS = Set.of("localhost", "127.0.0.1", "::1", "[::1]");
    private final ObjectMapper mapper;

    public LocalAccessFilter(ObjectMapper mapper, @Value("${bitfolio.access.mode:local}") String mode) {
        if (!"local".equals(mode)) {
            throw new IllegalStateException("Hospedagem compartilhada exige autenticação e autorização ainda não implementadas.");
        }
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("X-Content-Type-Options", "nosniff");
        if (!LOOPBACK.contains(req.getRemoteAddr()) || !HOSTS.contains(req.getServerName()) || !mesmaOrigem(req)) {
            negar(res);
            return;
        }
        if (!Set.of("GET", "HEAD", "OPTIONS").contains(req.getMethod())
                && !"1".equals(req.getHeader("X-Portfolio-Request"))) {
            negar(res);
            return;
        }
        chain.doFilter(req, res);
    }

    private boolean mesmaOrigem(HttpServletRequest req) {
        String origin = req.getHeader("Origin");
        if (origin == null) return true; // Clientes locais como curl não têm Origin.
        try {
            URI uri = URI.create(origin);
            int port = uri.getPort() == -1 ? "https".equals(uri.getScheme()) ? 443 : 80 : uri.getPort();
            return uri.getUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && (uri.getRawPath() == null || uri.getRawPath().isEmpty())
                    && req.getScheme().equals(uri.getScheme()) && req.getServerName().equals(uri.getHost())
                    && req.getServerPort() == port;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void negar(HttpServletResponse res) throws IOException {
        res.setStatus(403);
        res.setContentType("application/json");
        mapper.writeValue(res.getOutputStream(), new Erro("ACESSO_LOCAL_RESTRITO", "Acesso permitido apenas ao cliente local da aplicação."));
    }
}
