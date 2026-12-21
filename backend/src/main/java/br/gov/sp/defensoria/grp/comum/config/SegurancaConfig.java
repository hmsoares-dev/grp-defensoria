package br.gov.sp.defensoria.grp.comum.config;

import br.gov.sp.defensoria.grp.comum.acesso.RegrasDeAcesso;
import jakarta.servlet.DispatcherType;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

/**
 * A API só aceita tokens OpenID Connect emitidos pelo provedor de login (Keycloak federado ao AD).
 * O que cada usuário pode fazer vem dos perfis de acesso (módulo Perfis): ver RegrasDeAcesso e ServicoAcesso.
 * Papéis do realm cujo nome é o código de um perfil (ex.: ADMINISTRADOR) também dão esse perfil.
 */
@Configuration
class SegurancaConfig {

    @Bean
    @Profile("!local")
    SecurityFilterChain api(HttpSecurity http, RegrasDeAcesso regras,
            @Value("${springdoc.api-docs.enabled:false}") boolean documentacao) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    // Página de erro interna do servidor: barrada, todo erro viraria "acesso negado"
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    auth.requestMatchers("/actuator/health/**").permitAll();
                    if (documentacao) {
                        // Só quando ligada com GRP_SWAGGER=true (homologação)
                        auth.requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll();
                    }
                    // Cada endereço da API exige um nível em um módulo ou tarefa (módulo Perfis de acesso)
                    auth.requestMatchers("/api/**").access(regras);
                    auth.anyRequest().denyAll();
                })
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(new ConversorPapeis())))
                .build();
    }

    /**
     * Perfil "local": sem login, para desenvolver sem Keycloak. Vale o Administrador, mas as mesmas regras
     * de acesso são aplicadas, para conferir o que cada perfil vê (cabeçalho de simulação de perfil).
     * Nunca usar em homologação ou produção: ver TravaPerfilLocal.
     */
    @Bean
    @Profile("local")
    SecurityFilterChain local(HttpSecurity http, RegrasDeAcesso regras) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/**").access(regras)
                        .anyRequest().permitAll())
                .httpBasic(Customizer.withDefaults())
                .build();
    }

    /** Lê os papéis de realm_access.roles (formato do Keycloak) e usa o login do AD como nome do usuário. */
    static class ConversorPapeis implements Converter<Jwt, AbstractAuthenticationToken> {

        @Override
        public AbstractAuthenticationToken convert(Jwt jwt) {
            Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
            @SuppressWarnings("unchecked")
            Collection<String> papeis = realm == null ? List.of() : (Collection<String>) realm.getOrDefault("roles", List.of());
            List<GrantedAuthority> autoridades = papeis.stream()
                    .map(p -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + p.toUpperCase()))
                    .toList();
            String login = jwt.hasClaim("preferred_username") ? jwt.getClaimAsString("preferred_username") : jwt.getSubject();
            return new JwtAuthenticationToken(jwt, autoridades, login);
        }
    }
}
