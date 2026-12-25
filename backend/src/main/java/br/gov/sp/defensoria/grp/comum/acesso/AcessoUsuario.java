package br.gov.sp.defensoria.grp.comum.acesso;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * O que o usuário da requisição pode fazer: soma dos perfis que ele tem (vale o maior nível em cada área).
 *
 * @param administradorGeral se passa por cima das travas do GRP, com justificativa (veja Liberacao)
 * @param simulacao perfil que o Administrador está simulando no ambiente local; null no uso normal
 */
public record AcessoUsuario(String login, List<String> perfis, Map<Area, Nivel> niveis, boolean administradorGeral,
        String simulacao) {

    public Nivel nivel(Area area) {
        return niveis.get(area);
    }

    public boolean pode(Area area, Nivel exigido) {
        Nivel n = niveis.get(area);
        return n != null && n.cobre(exigido);
    }

    /** Se tem o nível em pelo menos uma das áreas (ex.: empenho é de Contratos e de Despesa sem contrato). */
    public boolean podeEmAlguma(Collection<Area> areas, Nivel exigido) {
        return areas.stream().anyMatch(a -> pode(a, exigido));
    }

    /** Acesso completo a todos os módulos e tarefas: Administrador ou Administrador Geral. */
    public boolean administrador() {
        return Arrays.stream(Area.values()).allMatch(a -> pode(a, Nivel.COMPLETO));
    }

    public boolean temAlgumAcesso() {
        return !niveis.isEmpty();
    }

    /** Se enxerga o módulo: tem acesso a ele ou a alguma tarefa dele. */
    public boolean enxerga(Area modulo) {
        return niveis.containsKey(modulo) || modulo.tarefas().stream().anyMatch(niveis::containsKey);
    }
}
