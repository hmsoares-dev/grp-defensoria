package br.gov.sp.defensoria.grp.comum.acesso;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    PerfilController(PerfilRepository perfis, UsuarioRepository usuarios) {
        this.perfis = perfis;
        this.usuarios = usuarios;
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
            Map<String, Nivel> acessos, long usuarios, long versao) {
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
                .sorted(Comparator.comparing((Perfil p) -> !p.isAcessoTotal()))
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
        return dto(perfis.save(new Perfil(r.nome(), r.descricao(), r.codigo(), acessos(r.acessos()))));
    }

    @PutMapping("/api/v1/perfis/{id}")
    @Transactional
    PerfilDto alterarPerfil(@PathVariable Long id, @Valid @RequestBody PerfilRequest r) {
        Perfil p = perfil(id);
        conferirNomeECodigo(r, id);
        p.definir(r.nome(), r.descricao(), r.codigo(), acessos(r.acessos()));
        return dto(perfis.saveAndFlush(p));
    }

    @DeleteMapping("/api/v1/perfis/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirPerfil(@PathVariable Long id) {
        Perfil p = perfil(id);
        if (p.isAcessoTotal()) {
            throw new RegraNegocioException("O perfil Administrador não pode ser excluído.");
        }
        long emUso = usuarios.contarComPerfil(id);
        if (emUso > 0) {
            throw new RegraNegocioException("Este perfil está com " + emUso + (emUso == 1 ? " usuário" : " usuários")
                    + ". Tire o perfil dos usuários antes de excluir.");
        }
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
        return new PerfilDto(p.getId(), p.getNome(), p.getDescricao(), p.getCodigo(), p.isAcessoTotal(), acessos,
                usuarios.contarComPerfil(p.getId()), p.getVersao());
    }

    // ---------- usuários ----------

    record PerfilResumoDto(Long id, String nome) {
    }

    record UsuarioDto(Long id, String login, String nome, boolean ativo, List<PerfilResumoDto> perfis) {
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
        u.definir(r.nome(), r.ativo() == null || r.ativo(), perfisPorId(r.perfis()));
        return dto(usuarios.save(u));
    }

    @PutMapping("/api/v1/usuarios/{id}")
    @Transactional
    UsuarioDto alterarUsuario(@PathVariable Long id, @Valid @RequestBody AlterarUsuarioRequest r) {
        Usuario u = usuarios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado"));
        u.definir(r.nome(), r.ativo() == null || r.ativo(), perfisPorId(r.perfis()));
        return dto(usuarios.saveAndFlush(u));
    }

    @DeleteMapping("/api/v1/usuarios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirUsuario(@PathVariable Long id) {
        usuarios.delete(usuarios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado")));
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
        return new UsuarioDto(u.getId(), u.getLogin(), u.getNome(), u.isAtivo(), lista);
    }
}
