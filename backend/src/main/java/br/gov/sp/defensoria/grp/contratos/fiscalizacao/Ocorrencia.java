package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Responsavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/**
 * Registro de ocorrência ou notificação à contratada feito pelo gestor ou fiscal (Lei 14.133/2021, art. 117, §1º:
 * o fiscal anota em registro próprio as ocorrências e determina o que for necessário para a regularização).
 */
@Entity
@Table(schema = "contratos", name = "ocorrencia")
public class Ocorrencia extends EntidadeAuditavel {

    public enum Tipo {
        OCORRENCIA, NOTIFICACAO
    }

    public enum Gravidade {
        LEVE, MEDIA, GRAVE
    }

    public enum Situacao {
        ABERTA, REGULARIZADA, ENCAMINHADA_SANCAO, ARQUIVADA
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @Column(nullable = false, updatable = false)
    private int numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Tipo tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Gravidade gravidade;

    @Column(name = "data_ocorrencia", nullable = false)
    private LocalDate dataOcorrencia;

    @Column(nullable = false, length = 200)
    private String assunto;

    @Column(nullable = false, length = 4000)
    private String descricao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responsavel_id")
    private Responsavel responsavel;

    /** Login de quem registrou sem estar designado (Administrador ou Direção do Departamento de Contratos). */
    @Column(name = "registrado_por_direcao", length = 100)
    private String registradoPorDirecao;

    @Column(name = "prazo_regularizacao")
    private LocalDate prazoRegularizacao;

    @Column(name = "data_ciencia")
    private LocalDate dataCiencia;

    @Column(length = 4000)
    private String resposta;

    @Column(name = "data_resposta")
    private LocalDate dataResposta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Situacao situacao;

    @Column(name = "data_encerramento")
    private LocalDate dataEncerramento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processo_sancionatorio_id")
    private ProcessoSancionatorio processoSancionatorio;

    public record Dados(Tipo tipo, Gravidade gravidade, LocalDate dataOcorrencia, String assunto, String descricao,
                        Responsavel responsavel, String registradoPorDirecao, LocalDate prazoRegularizacao, LocalDate dataCiencia, String resposta,
                        LocalDate dataResposta, Situacao situacao, LocalDate dataEncerramento) {
    }

    protected Ocorrencia() {
    }

    Ocorrencia(Contrato contrato, int numero, Dados d, LocalDate hoje) {
        this.contrato = contrato;
        this.numero = numero;
        definir(d, hoje);
    }

    void alterar(Dados d, LocalDate hoje) {
        definir(d, hoje);
    }

    private void definir(Dados d, LocalDate hoje) {
        if (d.dataOcorrencia().isAfter(hoje)) {
            throw new RegraNegocioException("A data da ocorrência não pode ser futura.");
        }
        if (d.responsavel() == null && d.registradoPorDirecao() == null) {
            throw new RegraNegocioException("Informe o gestor ou fiscal designado que registra a ocorrência.");
        }
        if (d.responsavel() != null) {
            if (!d.responsavel().getContrato().getId().equals(contrato.getId())) {
                throw new RegraNegocioException("Quem registra precisa ser gestor ou fiscal deste contrato.");
            }
            if (!d.responsavel().vigenteEm(d.dataOcorrencia())) {
                throw new RegraNegocioException(d.responsavel().getNome() + " não estava designado(a) para o contrato em "
                        + Formatos.data(d.dataOcorrencia()) + ".");
            }
        }
        if (d.prazoRegularizacao() != null && d.prazoRegularizacao().isBefore(d.dataOcorrencia())) {
            throw new RegraNegocioException("O prazo para regularizar não pode ser anterior à ocorrência.");
        }
        exigirOrdem(d.dataCiencia(), d.dataOcorrencia(), "A ciência da contratada não pode ser anterior à ocorrência.");
        exigirOrdem(d.dataResposta(), d.dataOcorrencia(), "A resposta da contratada não pode ser anterior à ocorrência.");
        if (d.dataResposta() != null && d.dataResposta().isAfter(hoje) || d.dataCiencia() != null && d.dataCiencia().isAfter(hoje)) {
            throw new RegraNegocioException("As datas de ciência e de resposta não podem ser futuras.");
        }
        Situacao nova = d.situacao() == null ? Situacao.ABERTA : d.situacao();
        if (processoSancionatorio != null) {
            nova = Situacao.ENCAMINHADA_SANCAO;
        } else if (nova == Situacao.ENCAMINHADA_SANCAO) {
            throw new RegraNegocioException("Para encaminhar à sanção, abra o processo sancionatório e vincule esta ocorrência a ele.");
        }
        if ((nova == Situacao.REGULARIZADA || nova == Situacao.ARQUIVADA) && d.dataEncerramento() == null) {
            throw new RegraNegocioException("Informe a data em que a ocorrência foi regularizada ou arquivada.");
        }
        exigirOrdem(d.dataEncerramento(), d.dataOcorrencia(), "O encerramento não pode ser anterior à ocorrência.");
        this.tipo = d.tipo();
        this.gravidade = d.gravidade();
        this.dataOcorrencia = d.dataOcorrencia();
        this.assunto = d.assunto().trim();
        this.descricao = d.descricao().trim();
        this.responsavel = d.responsavel();
        this.registradoPorDirecao = d.responsavel() == null ? d.registradoPorDirecao() : null;
        this.prazoRegularizacao = d.prazoRegularizacao();
        this.dataCiencia = d.dataCiencia();
        this.resposta = d.resposta() == null || d.resposta().isBlank() ? null : d.resposta().trim();
        this.dataResposta = d.dataResposta();
        this.situacao = nova;
        this.dataEncerramento = nova == Situacao.REGULARIZADA || nova == Situacao.ARQUIVADA ? d.dataEncerramento() : null;
    }

    private static void exigirOrdem(LocalDate depois, LocalDate antes, String mensagem) {
        if (depois != null && depois.isBefore(antes)) {
            throw new RegraNegocioException(mensagem);
        }
    }

    void vincular(ProcessoSancionatorio processo) {
        this.processoSancionatorio = processo;
        this.situacao = processo == null ? Situacao.ABERTA : Situacao.ENCAMINHADA_SANCAO;
        this.dataEncerramento = null;
    }

    /** Aberta e com o prazo de regularização vencido. */
    public boolean prazoVencido(LocalDate hoje) {
        return situacao == Situacao.ABERTA && prazoRegularizacao != null && prazoRegularizacao.isBefore(hoje);
    }

    public String numeroFormatado() {
        return String.format("%03d", numero);
    }

    public Contrato getContrato() { return contrato; }
    public int getNumero() { return numero; }
    public Tipo getTipo() { return tipo; }
    public Gravidade getGravidade() { return gravidade; }
    public LocalDate getDataOcorrencia() { return dataOcorrencia; }
    public String getAssunto() { return assunto; }
    public String getDescricao() { return descricao; }
    public Responsavel getResponsavel() { return responsavel; }
    public String getRegistradoPorDirecao() { return registradoPorDirecao; }
    public LocalDate getPrazoRegularizacao() { return prazoRegularizacao; }
    public LocalDate getDataCiencia() { return dataCiencia; }
    public String getResposta() { return resposta; }
    public LocalDate getDataResposta() { return dataResposta; }
    public Situacao getSituacao() { return situacao; }
    public LocalDate getDataEncerramento() { return dataEncerramento; }
    public ProcessoSancionatorio getProcessoSancionatorio() { return processoSancionatorio; }
}
