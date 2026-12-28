package br.gov.sp.defensoria.grp.portal.api;

import br.gov.sp.defensoria.grp.portal.aplicacao.Credenciais;
import br.gov.sp.defensoria.grp.portal.aplicacao.FornecedorLogado;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Login do fornecedor, separado do login dos servidores. Esta cadeia só cuida de /api/v1/portal/** e vem antes da
 * principal: a sessão do portal não abre nenhum outro endereço do GRP, e o token do AD não abre o portal.
 */
@Configuration
class SegurancaPortal {

    static final String CAMINHO = "/api/v1/portal";
    static final String COOKIE = "GRP_PORTAL";
    /** Uma página de outro site não consegue mandar este cabeçalho: com o SameSite do cookie, protege contra CSRF. */
    static final String CABECALHO = "X-GRP-Portal";

    private final boolean local;

    SegurancaPortal(Environment ambiente) {
        this.local = ambiente.acceptsProfiles(Profiles.of("local"));
    }

    @Bean
    @Order(1)
    SecurityFilterChain portal(HttpSecurity http, Credenciais credenciais) throws Exception {
        return http
                .securityMatcher(CAMINHO + "/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new FiltroSessao(credenciais), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new FiltroOrigem(), AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, CAMINHO + "/sessao", CAMINHO + "/convite", CAMINHO + "/ativacao").permitAll()
                        .requestMatchers(HttpMethod.DELETE, CAMINHO + "/sessao").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    /** O cookie não é lido por script e só vai para os endereços do portal. Fora do computador local, exige HTTPS. */
    void gravarSessao(HttpServletResponse resposta, String codigo) {
        resposta.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, codigo == null ? "" : codigo)
                .httpOnly(true).secure(!local).sameSite("Strict").path(CAMINHO)
                .maxAge(codigo == null ? Duration.ZERO : Duration.ofSeconds(-1)).build().toString());
    }

    static String codigoDaSessao(HttpServletRequest requisicao) {
        return Optional.ofNullable(requisicao.getCookies()).stream().flatMap(Arrays::stream)
                .filter(c -> COOKIE.equals(c.getName())).map(Cookie::getValue).findFirst().orElse(null);
    }

    /** Não é @Component: o Spring Boot aplicaria o filtro também fora desta cadeia. */
    private static final class FiltroSessao extends OncePerRequestFilter {

        private final Credenciais credenciais;

        FiltroSessao(Credenciais credenciais) {
            this.credenciais = credenciais;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
                throws ServletException, IOException {
            Optional<FornecedorLogado> logado = credenciais.daSessao(codigoDaSessao(requisicao));
            SecurityContext contexto = SecurityContextHolder.createEmptyContext();
            logado.ifPresent(f -> contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(f, null, List.of())));
            SecurityContextHolder.setContext(contexto);
            cadeia.doFilter(requisicao, resposta);
        }
    }

    private static final class FiltroOrigem extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
                throws ServletException, IOException {
            boolean leitura = List.of("GET", "HEAD").contains(requisicao.getMethod());
            if (!leitura && requisicao.getHeader(CABECALHO) == null) {
                resposta.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            cadeia.doFilter(requisicao, resposta);
        }
    }
}
