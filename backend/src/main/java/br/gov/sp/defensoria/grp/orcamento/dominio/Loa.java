package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** Lei Orçamentária Anual de um exercício. */
@Entity
@Table(schema = "orcamento", name = "loa")
public class Loa extends EntidadeAuditavel {

    @Column(nullable = false, updatable = false, unique = true)
    private short exercicio;

    @Column(name = "numero_lei", length = 30)
    private String numeroLei;

    @Column(name = "data_lei")
    private LocalDate dataLei;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(length = 500)
    private String observacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoLoa situacao = SituacaoLoa.EM_ELABORACAO;

    @Column(name = "publicada_em")
    private Instant publicadaEm;

    @Column(name = "publicada_por", length = 100)
    private String publicadaPor;

    protected Loa() {
    }

    public Loa(int exercicio, String numeroLei, LocalDate dataLei, LocalDate dataPublicacao, String observacao) {
        this.exercicio = (short) exercicio;
        definirDados(numeroLei, dataLei, dataPublicacao, observacao);
    }

    public void alterarDados(String numeroLei, LocalDate dataLei, LocalDate dataPublicacao, String observacao) {
        exigirAlteravel();
        definirDados(numeroLei, dataLei, dataPublicacao, observacao);
    }

    private void definirDados(String numeroLei, LocalDate dataLei, LocalDate dataPublicacao, String observacao) {
        if (dataLei != null && dataPublicacao != null && dataPublicacao.isBefore(dataLei)) {
            throw new RegraNegocioException("A data de publicação não pode ser anterior à data da lei.");
        }
        this.numeroLei = vazioComoNulo(numeroLei);
        this.dataLei = dataLei;
        this.dataPublicacao = dataPublicacao;
        this.observacao = vazioComoNulo(observacao);
    }

    /** Publica a LOA: exige número, data e publicação da lei e ao menos uma dotação. Depois disso só o Administrador Geral muda. */
    public void publicar(long quantidadeDotacoes, String usuario, Instant agora) {
        exigirEmElaboracao();
        if (numeroLei == null || dataLei == null || dataPublicacao == null) {
            throw new RegraNegocioException("Para publicar, informe o número da lei, a data da lei e a data de publicação.");
        }
        if (quantidadeDotacoes == 0) {
            throw new RegraNegocioException("Cadastre a despesa fixada (ao menos uma dotação) antes de publicar.");
        }
        this.situacao = SituacaoLoa.PUBLICADA;
        this.publicadaEm = agora;
        this.publicadaPor = usuario;
    }

    public void exigirEmElaboracao() {
        if (situacao == SituacaoLoa.PUBLICADA) {
            throw new RegraNegocioException("A LOA de " + exercicio + " já foi publicada e não pode mais ser alterada.");
        }
    }

    /** Mudança na lei cadastrada. Depois de publicada, só o Administrador Geral. */
    public void exigirAlteravel() {
        if (situacao == SituacaoLoa.PUBLICADA) {
            Liberacao.exigir(Trava.LOA_PUBLICADA, Trava.LOA_PUBLICADA.area(),
                    "A LOA de " + exercicio + " já foi publicada e não pode mais ser alterada.",
                    "A LOA de " + exercicio + " já foi publicada. A mudança altera a lei cadastrada no GRP: confira se ela "
                            + "bate com o Diário Oficial. Mudança de orçamento ao longo do ano é feita por crédito adicional.");
        }
    }

    private static String vazioComoNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public short getExercicio() { return exercicio; }
    public String getNumeroLei() { return numeroLei; }
    public LocalDate getDataLei() { return dataLei; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public String getObservacao() { return observacao; }
    public SituacaoLoa getSituacao() { return situacao; }
    public Instant getPublicadaEm() { return publicadaEm; }
    public String getPublicadaPor() { return publicadaPor; }
}
