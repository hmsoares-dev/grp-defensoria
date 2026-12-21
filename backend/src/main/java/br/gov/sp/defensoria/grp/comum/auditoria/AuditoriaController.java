package br.gov.sp.defensoria.grp.comum.auditoria;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Painel de Auditoria Unificada: consulta, para o Controle Interno e a Corregedoria, de tudo o que
 * mudou no GRP (inclusões, alterações, estornos, exclusões e mudanças de perfil), com filtros por
 * usuário, período, módulo e tipo, e exportação em planilha (CSV). Só leitura.
 */
@RestController
@RequestMapping("/api/v1/auditoria")
class AuditoriaController {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final int LIMITE_EXPORTACAO = 50_000;
    private static final TypeReference<List<EventoAuditoria.Alteracao>> LISTA = new TypeReference<>() {
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final JsonMapper json;

    AuditoriaController(NamedParameterJdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    record OpcaoDto(String codigo, String nome) {
    }

    record FiltrosDto(List<OpcaoDto> modulos, List<OpcaoDto> tipos, List<String> usuarios) {
    }

    record EventoDto(long id, OffsetDateTime ocorridoEm, String usuario, String modulo, String moduloNome, TipoEvento tipo,
            String tipoNome, String objeto, String tabela, String registroId, String descricao, String motivo,
            List<EventoAuditoria.Alteracao> alteracoes, String origem) {
    }

    record PaginaDto(List<EventoDto> itens, long total, int pagina, int tamanho) {
    }

    /** Opções dos filtros: módulos, tipos de evento e usuários que aparecem na trilha. */
    @GetMapping("/filtros")
    @Transactional(readOnly = true)
    FiltrosDto filtros() {
        List<OpcaoDto> modulos = Area.modulos().stream().map(a -> new OpcaoDto(a.chave(), a.nome())).toList();
        List<OpcaoDto> tipos = Arrays.stream(TipoEvento.values()).map(t -> new OpcaoDto(t.name(), t.nome())).toList();
        List<String> usuarios = jdbc.queryForList(
                "SELECT DISTINCT usuario FROM comum.evento_auditoria ORDER BY usuario", Map.of(), String.class);
        return new FiltrosDto(modulos, tipos, usuarios);
    }

    @GetMapping("/eventos")
    @Transactional(readOnly = true)
    PaginaDto eventos(@RequestParam(required = false) String usuario,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) List<String> modulo,
            @RequestParam(required = false) List<TipoEvento> tipo,
            @RequestParam(required = false) String texto,
            @RequestParam(required = false) String tabela,
            @RequestParam(required = false) String registro,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "50") int tamanho) {
        int tam = Math.clamp(tamanho, 1, 200);
        int pag = Math.max(0, pagina);
        Filtro f = filtro(usuario, de, ate, modulo, tipo, texto, tabela, registro);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM comum.evento_auditoria" + f.where, f.parametros, Long.class);
        f.parametros.addValue("limite", tam).addValue("deslocamento", (long) pag * tam);
        List<EventoDto> itens = jdbc.query("SELECT * FROM comum.evento_auditoria" + f.where
                + " ORDER BY ocorrido_em DESC, id DESC OFFSET :deslocamento ROWS FETCH FIRST :limite ROWS ONLY",
                f.parametros, (rs, n) -> evento(rs));
        return new PaginaDto(itens, total == null ? 0 : total, pag, tam);
    }

    /** Mesma consulta da tela, em planilha (CSV com ; para abrir direto no Excel). */
    @GetMapping("/eventos.csv")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> exportar(@RequestParam(required = false) String usuario,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) List<String> modulo,
            @RequestParam(required = false) List<TipoEvento> tipo,
            @RequestParam(required = false) String texto,
            @RequestParam(required = false) String tabela,
            @RequestParam(required = false) String registro) {
        Filtro f = filtro(usuario, de, ate, modulo, tipo, texto, tabela, registro);
        f.parametros.addValue("limite", LIMITE_EXPORTACAO);
        DateTimeFormatter formato = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("Data e hora;Usuário;Módulo;Tipo;Registro;Motivo;Campos alterados\r\n");
        jdbc.query("SELECT * FROM comum.evento_auditoria" + f.where
                + " ORDER BY ocorrido_em DESC, id DESC FETCH FIRST :limite ROWS ONLY", f.parametros, rs -> {
                    EventoDto e = evento(rs);
                    String campos = e.alteracoes() == null ? "" : String.join(" | ", e.alteracoes().stream()
                            .map(a -> a.campo() + ": " + (a.antes() == null ? "—" : a.antes()) + " → "
                                    + (a.depois() == null ? "—" : a.depois()))
                            .toList());
                    csv.append(String.join(";", celula(e.ocorridoEm().atZoneSameInstant(BRASILIA).format(formato)),
                            celula(e.usuario()), celula(e.moduloNome()), celula(e.tipoNome()), celula(e.descricao()),
                            celula(e.motivo()), celula(campos))).append("\r\n");
                });
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("auditoria-grp.csv", StandardCharsets.UTF_8).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String celula(String valor) {
        if (valor == null) {
            return "";
        }
        String v = valor.replace("\r", " ").replace("\n", " ");
        // Evita que o Excel trate o texto como fórmula
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    private record Filtro(String where, MapSqlParameterSource parametros) {
    }

    private static Filtro filtro(String usuario, LocalDate de, LocalDate ate, List<String> modulos, List<TipoEvento> tipos,
            String texto, String tabela, String registro) {
        if (de != null && ate != null && ate.isBefore(de)) {
            throw new RegraNegocioException("A data final do período é anterior à inicial.");
        }
        List<String> condicoes = new ArrayList<>();
        MapSqlParameterSource p = new MapSqlParameterSource();
        if (usuario != null && !usuario.isBlank()) {
            condicoes.add("lower(usuario) LIKE :usuario ESCAPE '\\'");
            p.addValue("usuario", "%" + curinga(usuario.strip().toLowerCase()) + "%");
        }
        if (de != null) {
            condicoes.add("ocorrido_em >= :de");
            p.addValue("de", de.atStartOfDay(BRASILIA).toOffsetDateTime());
        }
        if (ate != null) {
            condicoes.add("ocorrido_em < :ate");
            p.addValue("ate", ate.plusDays(1).atStartOfDay(BRASILIA).toOffsetDateTime());
        }
        if (modulos != null && !modulos.isEmpty()) {
            for (String m : modulos) {
                if (Area.daChave(m).filter(Area::ehModulo).isEmpty()) {
                    throw new RegraNegocioException("Módulo desconhecido: " + m);
                }
            }
            condicoes.add("modulo IN (:modulos)");
            p.addValue("modulos", modulos);
        }
        if (tipos != null && !tipos.isEmpty()) {
            condicoes.add("tipo IN (:tipos)");
            p.addValue("tipos", tipos.stream().map(Enum::name).toList());
        }
        if (texto != null && !texto.isBlank()) {
            condicoes.add("(lower(descricao) LIKE :texto ESCAPE '\\' OR lower(objeto) LIKE :texto ESCAPE '\\'"
                    + " OR lower(coalesce(motivo, '')) LIKE :texto ESCAPE '\\'"
                    + " OR lower(coalesce(alteracoes, '')) LIKE :texto ESCAPE '\\')");
            p.addValue("texto", "%" + curinga(texto.strip().toLowerCase()) + "%");
        }
        if (tabela != null && !tabela.isBlank()) {
            condicoes.add("tabela = :tabela");
            p.addValue("tabela", tabela.strip());
        }
        if (registro != null && !registro.isBlank()) {
            condicoes.add("registro_id = :registro");
            p.addValue("registro", registro.strip());
        }
        String where = condicoes.isEmpty() ? "" : " WHERE " + String.join(" AND ", condicoes);
        return new Filtro(where, p);
    }

    /** O que a pessoa digita é procurado como texto: % e _ não valem como curingas do SQL. */
    private static String curinga(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private EventoDto evento(ResultSet rs) throws SQLException {
        String modulo = rs.getString("modulo");
        TipoEvento tipo = TipoEvento.valueOf(rs.getString("tipo"));
        String alteracoes = rs.getString("alteracoes");
        return new EventoDto(rs.getLong("id"), rs.getObject("ocorrido_em", OffsetDateTime.class), rs.getString("usuario"),
                modulo, Area.daChave(modulo).map(Area::nome).orElse(modulo), tipo, tipo.nome(), rs.getString("objeto"),
                rs.getString("tabela"), rs.getString("registro_id"), rs.getString("descricao"), rs.getString("motivo"),
                alteracoes == null ? List.of() : json.readValue(alteracoes, LISTA), rs.getString("origem"));
    }
}
