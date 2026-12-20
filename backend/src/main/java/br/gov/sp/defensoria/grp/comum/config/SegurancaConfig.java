package br.gov.sp.defensoria.grp.comum.config;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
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
 * Perfis do GRP: CONSULTA, OPERADOR, GESTOR, ADMINISTRADOR (papéis do realm no Keycloak).
 */
@Configuration
class SegurancaConfig {

    @Bean
    @Profile("!local")
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**").permitAll()
                        // exclusão de lançamento e seu histórico: só o Administrador
                        .requestMatchers(HttpMethod.POST, "/api/v1/arrecadacoes/*/exclusao").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/v1/arrecadacoes/exclusoes").hasRole("ADMINISTRADOR")
                        // Tela inicial: todo usuário do GRP lê os próprios dados e personaliza a própria tela
                        .requestMatchers("/api/v1/usuario-atual", "/api/v1/usuario-atual/**")
                                .hasAnyRole("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")
                        // Módulo Tabelas (Unidades Gestoras, plano de contas, filtros de receita...): consultar e alterar só o Administrador
                        .requestMatchers("/api/v1/tabelas/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")
                        // Tabelas que ficam no módulo Tabelas (naturezas, fontes, classificações do orçamento e listas de
                        // apoio de contratos): todos consultam (para escolher nas telas), só o Administrador inclui/altera
                        .requestMatchers(HttpMethod.POST, "/api/v1/naturezas-receita", "/api/v1/fontes-recurso").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/v1/classificacoes-despesa/**", "/api/v1/apoio-contratos/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/meses-receita/**").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.POST, "/api/v1/loas/*/publicacao").hasRole("ADMINISTRADOR")
                        // Importação da LOA pelo PDF: cria programas, ações e fontes (tabelas do Administrador)
                        .requestMatchers("/api/v1/importacao-loa", "/api/v1/importacao-loa/**").hasRole("ADMINISTRADOR")
                        // Importação da POS e da PLOA (PDF ou planilha): cria programas, ações e fontes, como a da LOA
                        .requestMatchers("/api/v1/importacao-propostas/**").hasRole("ADMINISTRADOR")
                        // Arquivos da POS e da PLOA: excluir Gestor/Administrador (enviar: regra de propostas-orcamentarias)
                        .requestMatchers("/api/v1/arquivos-propostas/**").hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Arquivos da LOA: enviar e excluir Gestor/Administrador (baixar, todos: regra do GET acima)
                        .requestMatchers("/api/v1/arquivos-loa/**").hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Execução orçamentária: créditos e remanejamentos em rascunho Gestor/Administrador;
                        // efetivar (muda as dotações) só o Administrador, como publicar a LOA
                        .requestMatchers(HttpMethod.POST, "/api/v1/alteracoes-orcamentarias/*/efetivacao").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/v1/loas/**", "/api/v1/dotacoes/**", "/api/v1/alteracoes-orcamentarias/**",
                                "/api/v1/propostas-orcamentarias/**")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Contratos: desativação de anexo e exclusão de aditivo e da execução financeira só Gestor/Administrador;
                        // contratos, fornecedores, aditivos, gestores/fiscais e anexos também o Operador (regra geral abaixo)
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/aditivos/*", "/api/v1/empenhos/*",
                                "/api/v1/notas-lancamento/*", "/api/v1/programacoes-desembolso/*", "/api/v1/pagamentos/*")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Atas de Registro de Preço: excluir ARP, item ou pedido só Gestor/Administrador
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/atas/*", "/api/v1/itens-ata/*", "/api/v1/pedidos-ata/*")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Obras: recebimento provisório/definitivo só Gestor/Administrador
                        .requestMatchers(HttpMethod.PUT, "/api/v1/obras/*/recebimento/*").hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Obras: aprovar medição Gestor/Administrador; reabrir medição aprovada só Administrador
                        .requestMatchers(HttpMethod.POST, "/api/v1/obras/*/medicoes/*/reabertura").hasRole("ADMINISTRADOR")
                        .requestMatchers(HttpMethod.POST, "/api/v1/obras/*/medicoes/*/aprovacao")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Obras: excluir obra, situação, envio ao TCE-SP, medição ou registro do diário só Gestor/Administrador
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/obras/**").hasAnyRole("GESTOR", "ADMINISTRADOR")
                        // Frota: unidades e serviços, empresas e veículos só Gestor/Administrador (DIM); devolver
                        // atestado enviado e excluir revisão/reparo também. Atestados e manutenções: Operador+.
                        .requestMatchers(HttpMethod.POST, "/api/v1/frota/unidades", "/api/v1/frota/empresas",
                                "/api/v1/frota/veiculos", "/api/v1/frota/atestados/*/devolucao")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/frota/unidades/*", "/api/v1/frota/empresas/*",
                                "/api/v1/frota/veiculos/*")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/frota/manutencoes/*").hasAnyRole("GESTOR", "ADMINISTRADOR")
                        .requestMatchers("/api/v1/anexos/*/desativacao")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        .requestMatchers(HttpMethod.POST, "/api/v1/previsoes-receita", "/api/v1/previsoes-receita/**")
                                .hasAnyRole("GESTOR", "ADMINISTRADOR")
                        .requestMatchers("/api/**").hasAnyRole("OPERADOR", "GESTOR", "ADMINISTRADOR")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(new ConversorPapeis())))
                .build();
    }

    /** Perfil "local": sem login, para desenvolver sem Keycloak. Nunca usar em homologação ou produção. */
    @Bean
    @Profile("local")
    SecurityFilterChain local(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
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
