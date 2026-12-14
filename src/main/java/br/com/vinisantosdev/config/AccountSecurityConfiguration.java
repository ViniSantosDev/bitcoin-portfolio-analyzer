package br.com.vinisantosdev.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import java.net.URI;
import java.util.Arrays;

@Configuration
public class AccountSecurityConfiguration {
    public AccountSecurityConfiguration(@Value("${bitfolio.access.mode:local}") String mode, Environment env) {
        if (!mode.equals("local") && !mode.equals("google")) throw new IllegalStateException("Modo de acesso inválido.");
        if (mode.equals("google")) {
            if (!Arrays.asList(env.getActiveProfiles()).contains("google")) throw new IllegalStateException("Ative o perfil google para acesso hospedado.");
            URI publicUrl = URI.create(env.getRequiredProperty("BITFOLIO_PUBLIC_URL"));
            if (!"https".equals(publicUrl.getScheme()) || publicUrl.getHost() == null || publicUrl.getUserInfo() != null || publicUrl.getQuery() != null || publicUrl.getFragment() != null || publicUrl.toString().endsWith("/")) throw new IllegalStateException("BITFOLIO_PUBLIC_URL deve ser a URL HTTPS canônica, sem barra final.");
            String db = env.getRequiredProperty("spring.datasource.url");
            if (!db.startsWith("jdbc:postgresql:") && !db.startsWith("jdbc:h2:file:")) throw new IllegalStateException("O perfil Google exige armazenamento persistente; banco em memória não é permitido.");
        }
    }

    @Bean
    @ConditionalOnProperty(name = "bitfolio.access.mode", havingValue = "local", matchIfMissing = true)
    SecurityFilterChain localSecurity(HttpSecurity http) throws Exception {
        // LocalAccessFilter already enforces loopback, Origin and a mutation header.
        return http.authorizeHttpRequests(a -> a.anyRequest().permitAll()).csrf(c -> c.disable()).build();
    }

    @Bean
    @ConditionalOnProperty(name = "bitfolio.access.mode", havingValue = "google")
    SecurityFilterChain googleSecurity(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a
                .requestMatchers("/api/portfolios/**", "/api/processar").denyAll()
                .requestMatchers("/", "/index.html", "/*.css", "/*.js", "/*.mjs", "/manifest.webmanifest", "/icons/**", "/api/account", "/api/cotacao/atual", "/oauth2/**", "/login/**", "/error").permitAll()
                .anyRequest().authenticated())
            .oauth2Login(o -> o.defaultSuccessUrl("/#painel", true))
            .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor((req,res,ex) -> {
                res.setStatus(401); res.setContentType("application/json");
                res.getWriter().write("{\"codigo\":\"LOGIN_NECESSARIO\",\"mensagem\":\"Entre na sua conta Google para continuar.\"}");
            }, new AntPathRequestMatcher("/api/**")))
            .logout(l -> l.logoutSuccessUrl("/").invalidateHttpSession(true).clearAuthentication(true))
            .headers(h -> h.cacheControl(c -> {}))
            .build();
    }
}
