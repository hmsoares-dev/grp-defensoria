package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha;
import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import br.gov.sp.defensoria.grp.obras.infra.ItemPlanilhaRepository;
import br.gov.sp.defensoria.grp.obras.infra.MedicaoRepository;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Planilha orçamentária contratada da obra, no leiaute do FARO (TCE-SP). O FARO é obrigatório para obras e
 * serviços de engenharia acima de um valor, em até alguns dias depois de informar o Ajuste no Audesp (os dois em
 * Tabelas, Regras do sistema).
 */
@Service
@Transactional
public class PlanilhaService {

    public record Resumo(List<ItemPlanilha.Linha> itens, BigDecimal custoTotal, BigDecimal precoTotal,
                         List<String> avisos, String arquivo, java.time.Instant importadaEm, String importadaPor) {
    }

    private final ObrasService obras;
    private final ItemPlanilhaRepository itens;
    private final MedicaoRepository medicoes;
    private final AuditorAware<String> auditor;
    private final RegrasDoSistema regras;

    PlanilhaService(ObrasService obras, ItemPlanilhaRepository itens, MedicaoRepository medicoes,
                    AuditorAware<String> auditor, RegrasDoSistema regras) {
        this.regras = regras;
        this.obras = obras;
        this.itens = itens;
        this.medicoes = medicoes;
        this.auditor = auditor;
    }

    private void exigirSemMedicoes(Long obraId) {
        if (medicoes.existsByObraId(obraId)) {
            throw new RegraNegocioException("A obra já tem medições: a planilha não pode mais ser trocada nem excluída.");
        }
    }

    /** Acima deste valor o TCE-SP exige a planilha no FARO (Comunicado GP 10/2022), pela regra do dia do contrato. */
    @Transactional(readOnly = true)
    public BigDecimal limiteFaro(Contrato c) {
        return regras.numero(RegraSistema.OBRA_FARO_VALOR,
                c.dataAssinatura() != null ? c.dataAssinatura() : c.dataInicioVigencia());
    }

    @Transactional(readOnly = true)
    public boolean exigeFaro(Contrato c) {
        BigDecimal v = c.valorAtual() != null ? c.valorAtual() : c.valorOriginal();
        return v != null && v.compareTo(limiteFaro(c)) > 0;
    }

    /** Troca a planilha da obra pela do arquivo (todas as linhas de uma vez). */
    public Resumo importar(Long obraId, String nomeArquivo, byte[] conteudo) {
        obras.obra(obraId);
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("Escolha o arquivo da planilha.");
        }
        exigirSemMedicoes(obraId);
        PlanilhaFaro.Resultado r = PlanilhaFaro.ler(conteudo);
        itens.excluirDaObra(obraId);
        int ordem = 1;
        List<ItemPlanilha> novos = new ArrayList<>();
        for (ItemPlanilha.Linha l : r.linhas()) {
            novos.add(new ItemPlanilha(obraId, ordem++, l));
        }
        itens.saveAll(novos);
        // a exclusão em lote limpa o contexto do JPA: carrega a obra de novo para gravar a importação
        obras.obra(obraId).registrarPlanilha(nomeArquivo, auditor.getCurrentAuditor().orElse("sistema"));
        return resumo(obraId);
    }

    public void excluir(Long obraId) {
        obras.obra(obraId);
        exigirSemMedicoes(obraId);
        itens.excluirDaObra(obraId);
        obras.obra(obraId).limparPlanilha();
    }

    @Transactional(readOnly = true)
    public List<ItemPlanilha.Linha> linhas(Long obraId) {
        return itens.findByObraIdOrderByOrdem(obraId).stream().map(ItemPlanilha::linha).toList();
    }

    @Transactional(readOnly = true)
    public Resumo resumo(Long obraId) {
        Obra o = obras.obra(obraId);
        Contrato c = obras.contrato(o);
        List<ItemPlanilha.Linha> linhas = linhas(obraId);
        BigDecimal custo = linhas.stream().map(ItemPlanilha.Linha::custoTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal preco = linhas.stream().map(ItemPlanilha.Linha::precoTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Resumo(linhas, custo, preco, avisos(c, linhas, preco), o.getPlanilhaArquivo(),
                o.getPlanilhaImportadaEm(), o.getPlanilhaImportadaPor());
    }

    /** Avisos da planilha: contas que não fecham e total diferente do valor contratado. */
    List<String> avisos(Contrato c, List<ItemPlanilha.Linha> linhas, BigDecimal precoTotal) {
        if (linhas.isEmpty()) {
            return List.of();
        }
        List<String> avisos = new ArrayList<>(PlanilhaFaro.conferir(linhas));
        if (c.valorOriginal() != null && precoTotal.subtract(c.valorOriginal()).abs().compareTo(BigDecimal.ONE) > 0) {
            NumberFormat moeda = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"));
            avisos.add("O preço total da planilha (" + moeda.format(precoTotal) + ") é diferente do valor inicial do "
                    + "contrato (" + moeda.format(c.valorOriginal()) + ").");
        }
        return avisos;
    }

    /** Planilha no leiaute do FARO para baixar; sem itens, devolve o modelo vazio. */
    @Transactional(readOnly = true)
    public byte[] arquivoFaro(Long obraId) {
        return PlanilhaFaro.gerar(linhas(obraId));
    }

    public static byte[] modelo() {
        return PlanilhaFaro.gerar(List.of());
    }
}
