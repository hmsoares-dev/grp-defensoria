package br.gov.sp.defensoria.grp.unidades.aplicacao;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Onde a Unidade é usada nos outros módulos, para a página dela. */
@Service
@Transactional(readOnly = true)
public class UsosDaUnidade {

    public record Imovel(Long id, String nome, String endereco, String tipo, boolean ativo) {
    }

    /** @param papel GESTOR, FISCAL_TECNICO... com "(substituto)" à parte */
    public record Responsavel(Long contratoId, String contrato, String objeto, String nome, String papel, boolean substituto,
                              LocalDate inicio, LocalDate fim, boolean vigente) {
    }

    public record Frota(Long unidadeFrotaId, boolean ativa, boolean veiculoProprio, boolean locacao, boolean aplicativo,
                        boolean combustivel, long veiculos) {
    }

    private final JdbcClient jdbc;

    UsosDaUnidade(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Imovel> imoveis(Long unidadeId) {
        return jdbc.sql("""
                SELECT i.id, i.nome, concat_ws(' - ', nullif(concat_ws(', ', i.logradouro, i.numero, i.complemento), ''),
                       i.bairro, i.municipio || '/' || i.uf) AS endereco, t.descricao AS tipo, i.ativo
                  FROM imoveis.imovel_unidade iu
                  JOIN imoveis.imovel i ON i.id = iu.imovel_id
                  JOIN imoveis.item_apoio t ON t.id = i.tipo_imovel_id
                 WHERE iu.unidade_id = ? ORDER BY i.ativo DESC, i.nome""").param(unidadeId).query(Imovel.class).list();
    }

    public List<Responsavel> responsaveis(Long unidadeId) {
        return jdbc.sql("""
                SELECT c.id AS contrato_id, c.numero || '/' || c.ano AS contrato, c.objeto, r.nome, r.papel, r.substituto,
                       r.data_inicio AS inicio, r.data_fim AS fim,
                       coalesce(r.data_inicio, current_date) <= current_date AND coalesce(r.data_fim, current_date) >= current_date AS vigente
                  FROM contratos.responsavel r
                  JOIN contratos.contrato c ON c.id = r.contrato_id
                 WHERE r.unidade_id = ? ORDER BY vigente DESC, r.nome, c.ano DESC, c.numero DESC""")
                .param(unidadeId).query(Responsavel.class).list();
    }

    /** Nula quando a Unidade não está na Frota. */
    public Frota frota(Long unidadeId) {
        return jdbc.sql("""
                SELECT f.id AS unidade_frota_id, f.ativa, f.usa_veiculo_proprio AS veiculo_proprio, f.usa_locacao AS locacao,
                       f.usa_aplicativo AS aplicativo, f.usa_combustivel AS combustivel,
                       (SELECT count(*) FROM frota.veiculo v WHERE v.unidade_id = f.id AND v.ativo) AS veiculos
                  FROM frota.unidade f WHERE f.unidade_defensoria_id = ?""")
                .param(unidadeId).query(Frota.class).optional().orElse(null);
    }
}
