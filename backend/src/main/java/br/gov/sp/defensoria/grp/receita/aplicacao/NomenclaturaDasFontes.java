package br.gov.sp.defensoria.grp.receita.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NomenclaturaFonte;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NomenclaturaFonteRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Código e nome das fontes de recurso, com início, fim e histórico. A fonte é a mesma antes e depois da mudança:
 * lançamentos, previsões e dotações continuam ligados a ela, e o nome usado em cada época fica guardado.
 */
@Service
@Transactional
public class NomenclaturaDasFontes {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final FonteRecursoRepository fontes;
    private final NomenclaturaFonteRepository nomes;

    NomenclaturaDasFontes(FonteRecursoRepository fontes, NomenclaturaFonteRepository nomes) {
        this.fontes = fontes;
        this.nomes = nomes;
    }

    public FonteRecurso incluir(String codigo, String descricao) {
        String cod = codigo.trim();
        LocalDate hoje = LocalDate.now();
        exigirCodigoLivre(null, cod, hoje);
        FonteRecurso fonte = fontes.save(new FonteRecurso(cod, descricao.trim()));
        nomes.save(new NomenclaturaFonte(fonte.getId(), cod, descricao.trim(), hoje, "Cadastro da fonte."));
        return fonte;
    }

    /** @param inicio dia em que o nome novo começa a valer; vazio, hoje */
    void mudar(FonteRecurso fonte, String codigo, String descricao, LocalDate inicio, String motivo) {
        LocalDate hoje = LocalDate.now();
        LocalDate desde = inicio == null ? hoje : inicio;
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Informe o motivo da mudança do código ou da descrição.");
        }
        if (desde.isBefore(hoje)) {
            throw new RegraNegocioException("A mudança só pode valer a partir de hoje: o que já passou não muda.");
        }
        NomenclaturaFonte ultimo = nomes.findAllByFonteIdOrderByInicioDesc(fonte.getId()).getFirst();
        if (ultimo.getInicio().isAfter(hoje)) {
            throw new RegraNegocioException("Esta fonte já tem uma mudança marcada para " + ultimo.getInicio().format(DATA)
                    + ". Cancele essa mudança antes de marcar outra.");
        }
        exigirCodigoLivre(fonte.getId(), codigo, desde);
        if (ultimo.getInicio().equals(desde)) {
            ultimo.corrigir(codigo, descricao, motivo.trim());
        } else {
            ultimo.encerrar(desde.minusDays(1));
            // grava o fim antes da nova linha: o banco só aceita um período em aberto por fonte
            nomes.saveAndFlush(ultimo);
            nomes.save(new NomenclaturaFonte(fonte.getId(), codigo, descricao, desde, motivo.trim()));
        }
        if (desde.equals(hoje)) {
            fonte.nomear(codigo, descricao);
        }
    }

    /** Desiste de uma mudança que ainda não começou. O que já valeu nunca sai do histórico. */
    void cancelarMudanca(FonteRecurso fonte) {
        List<NomenclaturaFonte> periodos = nomes.findAllByFonteIdOrderByInicioDesc(fonte.getId());
        NomenclaturaFonte ultimo = periodos.getFirst();
        if (!ultimo.getInicio().isAfter(LocalDate.now())) {
            throw new RegraNegocioException("Não há mudança marcada para esta fonte.");
        }
        NomenclaturaFonte atual = periodos.get(1);
        exigirCodigoLivre(fonte.getId(), atual.getCodigo(), ultimo.getInicio());
        nomes.delete(ultimo);
        nomes.flush();
        atual.reabrir();
    }

    private void exigirCodigoLivre(Long fonteId, String codigo, LocalDate inicio) {
        if (nomes.fontesComCodigo(codigo, inicio).stream().anyMatch(id -> !id.equals(fonteId))) {
            throw new RegraNegocioException("Já existe fonte de recurso com o código " + codigo + ".");
        }
    }
}
