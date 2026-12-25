package br.gov.sp.defensoria.grp.comum.acesso;

import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.auditoria.EventoAuditoria.Alteracao;
import br.gov.sp.defensoria.grp.comum.auditoria.RegistroAuditoria;
import br.gov.sp.defensoria.grp.comum.auditoria.TipoEvento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Módulo Perfis de acesso: perfis (nível em cada módulo/tarefa) e usuários com seus perfis. */
@RestController
class PerfilController {

    private final PerfilRepository perfis;
    private final UsuarioRepository usuarios;
    private final RegistroAuditoria auditoria;

    PerfilController(PerfilRepository perfis, UsuarioRepository usuarios, RegistroAuditoria auditoria) {
        this.perfis = perfis;
        this.usuarios = usuarios;
        this.auditoria = auditoria;
    }

    // ---------- catálogo de módulos, tarefas e níveis ----------

    record AreaDto(String chave, String nome, String descricao, String modulo) {
    }

    record NivelDto(Nivel codigo, String nome) {
    }

    record CatalogoDto(List<AreaDto> areas, List<NivelDto> niveis) {
    }

    @GetMapping("/api/v1/acesso/areas")
    CatalogoDto catalogo() {
        List<AreaDto> areas = Arrays.stream(Area.values())
                .map(a -> new AreaDto(a.chave(), a.nome(), a.descricao(), a.ehModulo() ? null : a.modulo().chave()))
                .toList();
        List<NivelDto> niveis = Arrays.stream(Nivel.values()).map(n -> new NivelDto(n, n.nome())).toList();
        return new CatalogoDto(areas, niveis);
    }

    // ---------- perfis ----------

    record PerfilDto(Long id, String nome, String descricao, String codigo, boolean acessoTotal,
            boolean administradorGeral, Map<String, Nivel> acessos, long usuarios, Versao versao) {
    }

    private static final String CODIGO = "^[A-Za-z0-9_]{0,40}$";

    record PerfilRequest(
            @NotBlank(message = "Informe o nome do perfil") @Size(max = 80, message = "Nome: no máximo 80 caracteres")
            String nome,
            @Size(max = 300, message = "Descrição: no máximo 300 caracteres") String descricao,
            @Pattern(regexp = CODIGO, message = "Código: só letras sem acento, números e _ (até 40)") String codigo,
            @NotNull(message = "Informe os acessos") Map<String, Nivel> acessos) {
    }

    @GetMapping("/api/v1/perfis")
    @Transactional(readOnly = true)
    List<PerfilDto> listarPerfis() {
        return perfis.findAllByOrderByNomeAsc().stream()
                .sorted(Comparator.comparing((Perfil p) -> !p.isAcessoTotal()).thenComparing(Perfil::isAdministradorGeral))
                .map(this::dto)
                .toList();
    }

    @GetMapping("/api/v1/perfis/{id}")
    @Transactional(readOnly = true)
    PerfilDto consultarPerfil(@PathVariable Long id) {
        return dto(perfil(id));
    }

    @PostMapping("/api/v1/perfis")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    PerfilDto incluirPerfil(@Valid @RequestBody PerfilRequest r) {
        conferirNomeECodigo(r, null);
        Perfil p = perfis.saveAndFlush(new Perfil(r.nome(), r.descricao(), r.codigo(), acessos(r.acessos())));
        auditarPerfil(p, "criado", null, FotoPerfil.de(p));
        return dto(p);
    }

    @PutMapping("/api/v1/perfis/{id}")
    @Transactional
    PerfilDto alterarPerfil(@PathVariable Long id, @Valid @RequestBody PerfilRequest r) {
        Perfil p = perfil(id);
        conferirNomeECodigo(r, id);
        FotoPerfil antes = FotoPerfil.de(p);
        p.definir(r.nome(), r.descricao(), r.codigo(), acessos(r.acessos()));
        Perfil salvo = perfis.saveAndFlush(p);
        auditarPerfil(salvo, "alterado", antes, FotoPerfil.de(salvo));
        return dto(salvo);
    }

    @DeleteMapping("/api/v1/perfis/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirPerfil(@PathVariable Long id) {
        Perfil p = perfil(id);
        if (p.isAcessoTotal()) {
            throw new RegraNegocioException("O perfil " + p.getNome() + " não pode ser excluído.");
        }
        long emUso = usuarios.contarComPerfil(id);
        if (emUso > 0) {
            throw new RegraNegocioException("Este perfil está com " + emUso + (emUso == 1 ? " usuário" : " usuários")
                    + ". Tire o perfil dos usuários antes de excluir.");
        }
        auditarPerfil(p, "excluído", FotoPerfil.de(p), null);
        perfis.delete(p);
    }

    private void conferirNomeECodigo(PerfilRequest r, Long id) {
        perfis.buscarPorNome(r.nome().strip())
                .filter(p -> !p.getId().equals(id))
                .ifPresent(p -> {
                    throw new RegraNegocioException("Já existe um perfil com o nome " + p.getNome() + ".");
                });
        if (r.codigo() != null && !r.codigo().isBlank()) {
            perfis.findByCodigo(r.codigo().strip().toUpperCase())
                    .filter(p -> !p.getId().equals(id))
                    .ifPresent(p -> {
                        throw new RegraNegocioException("O código " + p.getCodigo() + " já é do perfil " + p.getNome() + ".");
                    });
        }
    }

    private static Map<Area, Nivel> acessos(Map<String, Nivel> pedido) {
        Map<Area, Nivel> acessos = new EnumMap<>(Area.class);
        pedido.forEach((chave, nivel) -> {
            Area area = Area.daChave(chave)
                    .orElseThrow(() -> new RegraNegocioException("Módulo ou tarefa desconhecido: " + chave));
            if (nivel != null) {
                acessos.put(area, nivel);
            }
        });
        if (acessos.isEmpty()) {
            throw new RegraNegocioException("Dê acesso a pelo menos um módulo ou tarefa.");
        }
        return acessos;
    }

    private Perfil perfil(Long id) {
        return perfis.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Perfil não encontrado"));
    }

    private PerfilDto dto(Perfil p) {
        Map<String, Nivel> acessos = new LinkedHashMap<>();
        p.niveis().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> acessos.put(e.getKey().chave(), e.getValue()));
        return new PerfilDto(p.getId(), p.getNome(), p.getDescricao(), p.getCodigo(), p.isAcessoTotal(),
                p.isAdministradorGeral(), acessos,
                usuarios.contarComPerfil(p.getId()), Versao.de(p));
    }

    // ---------- usuários ----------

    record PerfilResumoDto(Long id, String nome) {
    }

    record UsuarioDto(Long id, String login, String nome, boolean ativo, List<PerfilResumoDto> perfis, Versao versao) {
    }

    private static final String LOGIN = "^[A-Za-z0-9._@-]{2,100}$";

    record NovoUsuarioRequest(
            @NotBlank(message = "Informe o login") @Pattern(regexp = LOGIN, message = "Login: o mesmo usado na rede (AD), sem espaços")
            String login,
            @NotBlank(message = "Informe o nome") @Size(max = 150, message = "Nome: no máximo 150 caracteres") String nome,
            Boolean ativo,
            @NotNull(message = "Informe os perfis") List<Long> perfis) {
    }

    record AlterarUsuarioRequest(
            @NotBlank(message = "Informe o nome") @Size(max = 150, message = "Nome: no máximo 150 caracteres") String nome,
            Boolean ativo,
            @NotNull(message = "Informe os perfis") List<Long> perfis) {
    }

    @GetMapping("/api/v1/usuarios")
    @Transactional(readOnly = true)
    List<UsuarioDto> listarUsuarios() {
        return usuarios.findAllByOrderByNomeAsc().stream().map(PerfilController::dto).toList();
    }

    @PostMapping("/api/v1/usuarios")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    UsuarioDto incluirUsuario(@Valid @RequestBody NovoUsuarioRequest r) {
        usuarios.buscarPorLogin(r.login().strip()).ifPresent(u -> {
            throw new RegraNegocioException("O login " + u.getLogin() + " já está cadastrado (" + u.getNome() + ").");
        });
        Usuario u = new Usuario(r.login());
        List<Perfil> novos = perfisPorId(r.perfis());
        exigirAdministradorGeral(u, novos);
        u.definir(r.nome(), r.ativo() == null || r.ativo(), novos);
        Usuario salvo = usuarios.saveAndFlush(u);
        auditarUsuario(salvo, "cadastrado", null, FotoUsuario.de(salvo));
        return dto(salvo);
    }

    @PutMapping("/api/v1/usuarios/{id}")
    @Transactional
    UsuarioDto alterarUsuario(@PathVariable Long id, @Valid @RequestBody AlterarUsuarioRequest r) {
        Usuario u = usuarios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado"));
        FotoUsuario antes = FotoUsuario.de(u);
        List<Perfil> novos = perfisPorId(r.perfis());
        exigirAdministradorGeral(u, novos);
        u.definir(r.nome(), r.ativo() == null || r.ativo(), novos);
        Usuario salvo = usuarios.saveAndFlush(u);
        auditarUsuario(salvo, "alterado", antes, FotoUsuario.de(salvo));
        return dto(salvo);
    }

    @DeleteMapping("/api/v1/usuarios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirUsuario(@PathVariable Long id) {
        Usuario u = usuarios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado"));
        exigirAdministradorGeral(u, List.of());
        auditarUsuario(u, "excluído", FotoUsuario.de(u), null);
        usuarios.delete(u);
    }

    /** Dar o perfil Administrador Geral, ou mexer em quem o tem, é só para outro Administrador Geral. */
    private static void exigirAdministradorGeral(Usuario u, List<Perfil> novos) {
        boolean envolvido = u.getPerfis().stream().anyMatch(Perfil::isAdministradorGeral)
                || novos.stream().anyMatch(Perfil::isAdministradorGeral);
        if (envolvido && !Liberacao.administradorGeral()) {
            throw new RegraNegocioException("Só um Administrador Geral pode dar ou tirar o perfil Administrador Geral, "
                    + "ou alterar e excluir um usuário que tem esse perfil.");
        }
    }

    // ---------- trilha de auditoria (mudanças de perfil e de acesso) ----------

    /** Estado de um perfil para comparar antes e depois. */
    private record FotoPerfil(String nome, String descricao, String codigo, Map<Area, Nivel> niveis) {
        static FotoPerfil de(Perfil p) {
            Map<Area, Nivel> niveis = new EnumMap<>(Area.class);
            niveis.putAll(p.niveis());
            return new FotoPerfil(p.getNome(), p.getDescricao(), p.getCodigo(), niveis);
        }
    }

    private record FotoUsuario(String nome, boolean ativo, String perfis) {
        static FotoUsuario de(Usuario u) {
            return new FotoUsuario(u.getNome(), u.isAtivo(), u.getPerfis().stream().map(Perfil::getNome)
                    .sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", ")));
        }
    }

    private void auditarPerfil(Perfil p, String acao, FotoPerfil antes, FotoPerfil depois) {
        List<Alteracao> mudou = new ArrayList<>();
        comparar(mudou, "Nome", antes == null ? null : antes.nome(), depois == null ? null : depois.nome());
        comparar(mudou, "Descrição", antes == null ? null : antes.descricao(), depois == null ? null : depois.descricao());
        comparar(mudou, "Código (grupo no login)", antes == null ? null : antes.codigo(),
                depois == null ? null : depois.codigo());
        for (Area area : Area.values()) {
            Nivel n1 = antes == null ? null : antes.niveis().get(area);
            Nivel n2 = depois == null ? null : depois.niveis().get(area);
            comparar(mudou, "Acesso: " + nomeDaArea(area), n1 == null ? null : n1.nome(), n2 == null ? null : n2.nome());
        }
        if (mudou.isEmpty()) {
            return;
        }
        auditoria.registrar(Area.PERFIS, TipoEvento.ACESSO, "Perfil", "comum.perfil_acesso", p.getId(),
                "Perfil " + p.getNome() + " " + acao, null, mudou);
    }

    private void auditarUsuario(Usuario u, String acao, FotoUsuario antes, FotoUsuario depois) {
        List<Alteracao> mudou = new ArrayList<>();
        comparar(mudou, "Nome", antes == null ? null : antes.nome(), depois == null ? null : depois.nome());
        comparar(mudou, "Ativo", antes == null ? null : simNao(antes.ativo()), depois == null ? null : simNao(depois.ativo()));
        comparar(mudou, "Perfis", antes == null ? null : antes.perfis(), depois == null ? null : depois.perfis());
        if (mudou.isEmpty()) {
            return;
        }
        auditoria.registrar(Area.PERFIS, TipoEvento.ACESSO, "Usuário", "comum.usuario_perfil", u.getId(),
                "Usuário " + u.getLogin() + " (" + u.getNome() + ") " + acao, null, mudou);
    }

    private static void comparar(List<Alteracao> lista, String campo, String antes, String depois) {
        String a = antes == null || antes.isEmpty() ? null : antes;
        String d = depois == null || depois.isEmpty() ? null : depois;
        if (!Objects.equals(a, d)) {
            lista.add(new Alteracao(campo, a, d));
        }
    }

    private static String simNao(boolean valor) {
        return valor ? "Sim" : "Não";
    }

    private static String nomeDaArea(Area a) {
        return a.ehModulo() ? a.nome() : a.modulo().nome() + " › " + a.nome();
    }

    private List<Perfil> perfisPorId(List<Long> ids) {
        List<Long> unicos = ids.stream().filter(Objects::nonNull).distinct().toList();
        List<Perfil> encontrados = perfis.findAllById(unicos);
        if (encontrados.size() != unicos.size()) {
            throw new RegraNegocioException("Perfil não encontrado. Atualize a tela e tente de novo.");
        }
        return encontrados;
    }

    private static UsuarioDto dto(Usuario u) {
        List<PerfilResumoDto> lista = u.getPerfis().stream()
                .map(p -> new PerfilResumoDto(p.getId(), p.getNome()))
                .sorted(Comparator.comparing(PerfilResumoDto::nome, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new UsuarioDto(u.getId(), u.getLogin(), u.getNome(), u.isAtivo(), lista, Versao.de(u));
    }
}
