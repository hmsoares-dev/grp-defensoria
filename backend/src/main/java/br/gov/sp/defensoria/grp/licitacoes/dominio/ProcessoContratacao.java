package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.ConclusaoParecer;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.Forma;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoProcesso;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Processo de contratação: uma licitação (art. 17 da Lei 14.133/2021) ou uma contratação direta por dispensa
 * ou inexigibilidade (art. 72). Começa na fase preparatória (itens do PCA, ETP, TR, pesquisa de preços,
 * parecer jurídico) e avança pelas fases até ser homologado ou encerrado de outra forma.
 */
@Entity
@Table(schema = "licitacoes", name = "processo")
public class ProcessoContratacao extends EntidadeAuditavel {

    /** Processo administrativo no padrão da Defensoria: AAAA/NNNNNNN (ex.: 2026/0014587). */
    private static final Pattern PROCESSO = Pattern.compile("\\d{4}/\\d{7}");

    public record Dados(Long unidadeGestoraId, String processoAdministrativo, Forma forma, String objeto,
                        String informacaoComplementar, Integer modalidade, Integer instrumentoConvocatorio,
                        Integer modoDisputa, Integer criterioJulgamento, Integer amparoLegal, Boolean srp,
                        String numeroCompra, LocalDateTime dataAberturaProposta,
                        LocalDateTime dataEncerramentoProposta, String linkSistemaOrigem,
                        String justificativaPresencial, String agenteContratacao, String equipeApoio,
                        String justificativaForaPca) {
    }

    public record DadosPreparatoria(LocalDate parecerJuridicoData, ConclusaoParecer parecerJuridicoConclusao,
                                    String parecerJuridicoObservacao, String disponibilidadeOrcamentaria,
                                    LocalDate autorizacaoData, String autorizacaoAutoridade) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private short ano;

    @Column(nullable = false)
    private int numero;

    @Column(name = "processo_administrativo", nullable = false, length = 30)
    private String processoAdministrativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Forma forma;

    @Column(nullable = false, length = 5120)
    private String objeto;

    @Column(name = "informacao_complementar", length = 5120)
    private String informacaoComplementar;

    @Column(nullable = false)
    private int modalidade;

    @Column(name = "instrumento_convocatorio", nullable = false)
    private int instrumentoConvocatorio;

    @Column(name = "modo_disputa", nullable = false)
    private int modoDisputa;

    @Column(name = "criterio_julgamento", nullable = false)
    private int criterioJulgamento;

    @Column(name = "amparo_legal", nullable = false)
    private int amparoLegal;

    @Column(nullable = false)
    private boolean srp;

    @Column(name = "numero_compra", length = 50)
    private String numeroCompra;

    @Column(name = "data_abertura_proposta")
    private LocalDateTime dataAberturaProposta;

    @Column(name = "data_encerramento_proposta")
    private LocalDateTime dataEncerramentoProposta;

    @Column(name = "link_sistema_origem", length = 512)
    private String linkSistemaOrigem;

    @Column(name = "justificativa_presencial", length = 512)
    private String justificativaPresencial;

    @Column(name = "agente_contratacao", length = 200)
    private String agenteContratacao;

    @Column(name = "equipe_apoio", length = 1000)
    private String equipeApoio;

    @Column(name = "justificativa_fora_pca", length = 2000)
    private String justificativaForaPca;

    @Column(name = "parecer_juridico_data")
    private LocalDate parecerJuridicoData;

    @Enumerated(EnumType.STRING)
    @Column(name = "parecer_juridico_conclusao", length = 25)
    private ConclusaoParecer parecerJuridicoConclusao;

    @Column(name = "parecer_juridico_observacao", length = 2000)
    private String parecerJuridicoObservacao;

    @Column(name = "disponibilidade_orcamentaria", length = 1000)
    private String disponibilidadeOrcamentaria;

    @Column(name = "autorizacao_data")
    private LocalDate autorizacaoData;

    @Column(name = "autorizacao_autoridade", length = 200)
    private String autorizacaoAutoridade;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private Fase fase = Fase.PREPARATORIA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoProcesso situacao = SituacaoProcesso.EM_ANDAMENTO;

    @Column(name = "motivo_situacao", length = 1000)
    private String motivoSituacao;

    @Column(name = "data_homologacao")
    private LocalDate dataHomologacao;

    @Column(name = "pncp_ano")
    private Short pncpAno;

    @Column(name = "pncp_sequencial")
    private Integer pncpSequencial;

    @Column(name = "pncp_enviado_em")
    private Instant pncpEnviadoEm;

    @Column(name = "pncp_pendente", nullable = false)
    private boolean pncpPendente;

    protected ProcessoContratacao() {
    }

    public ProcessoContratacao(UnidadeGestora unidadeGestora, int ano, int numero) {
        this.unidadeGestora = unidadeGestora;
        this.ano = (short) ano;
        this.numero = numero;
    }

    public void exigirEmAndamento() {
        if (situacao != SituacaoProcesso.EM_ANDAMENTO) {
            throw new RegraNegocioException("O processo " + numeroAno() + " está "
                    + situacao.name().toLowerCase().replace('_', ' ') + " e não pode ser alterado.");
        }
    }

    /** Alterar dados: processo encerrado só o Administrador Geral altera; o suspenso precisa ser retomado. */
    public void exigirAlteravel() {
        if (!situacao.encerrada()) {
            exigirEmAndamento();
            return;
        }
        String esta = "O processo " + numeroAno() + " já foi encerrado (" + situacao.name().toLowerCase() + ")";
        Liberacao.exigir(Trava.LICITACAO_ENCERRADA, Trava.LICITACAO_ENCERRADA.area(), esta + " e não pode ser alterado.",
                esta + ". A mudança vale no processo já encerrado, que continua encerrado."
                        + (publicado() ? " O PNCP só fica sabendo quando as alterações forem enviadas na aba PNCP." : ""));
    }

    /** Itens, ETP, TR e pesquisa de preços só mudam na fase preparatória. */
    public void exigirPreparatoria() {
        exigirAlteravel();
        if (fase != Fase.PREPARATORIA && !situacao.encerrada()) {
            Liberacao.exigir(Trava.LICITACAO_FORA_DA_PREPARATORIA, Trava.LICITACAO_FORA_DA_PREPARATORIA.area(),
                    "O processo já saiu da fase preparatória: itens, ETP, TR e pesquisa de preços não mudam mais.",
                    "O processo já saiu da fase preparatória. A mudança em itens, ETP, TR ou preços vale para um "
                            + "processo já divulgado.");
        }
    }

    public void alterar(Dados d) {
        exigirAlteravel();
        String pa = Textos.obrigatorio(d.processoAdministrativo(), 30, "O número do processo administrativo");
        if (!PROCESSO.matcher(pa).matches()) {
            throw new RegraNegocioException("Processo administrativo no formato AAAA/NNNNNNN (ex.: 2026/0014587).");
        }
        Forma novaForma = Textos.exigir(d.forma(), "A forma de contratação");
        if (forma != null && novaForma != forma && fase != Fase.PREPARATORIA) {
            if (fase != Fase.ENCERRADA && !Fase.sequencia(novaForma).contains(fase)) {
                throw new RegraNegocioException("A fase atual não existe na nova forma de contratação. Volte a fase antes de trocar a forma.");
            }
            if (!situacao.encerrada()) {
                Liberacao.exigir(Trava.LICITACAO_FORA_DA_PREPARATORIA, Trava.LICITACAO_FORA_DA_PREPARATORIA.area(),
                        "A forma de contratação só muda na fase preparatória.",
                        "O processo já saiu da fase preparatória. A forma de contratação muda em um processo já divulgado.");
            }
        }
        this.processoAdministrativo = pa;
        this.forma = novaForma;
        this.objeto = Textos.obrigatorio(d.objeto(), 5120, "O objeto");
        this.informacaoComplementar = Textos.opcional(d.informacaoComplementar(), 5120, "A informação complementar");
        this.modalidade = Textos.exigir(d.modalidade(), "A modalidade");
        boolean direta = forma != Forma.LICITACAO;
        boolean modalidadeDireta = modalidade == 8 || modalidade == 9;
        if (direta != modalidadeDireta) {
            throw new RegraNegocioException(direta
                    ? "Contratação direta usa a modalidade Dispensa ou Inexigibilidade."
                    : "Licitação não usa a modalidade Dispensa nem Inexigibilidade.");
        }
        if (forma == Forma.DISPENSA && modalidade != 8 || forma == Forma.INEXIGIBILIDADE && modalidade != 9) {
            throw new RegraNegocioException("A modalidade deve ser a mesma da forma de contratação.");
        }
        this.instrumentoConvocatorio = Textos.exigir(d.instrumentoConvocatorio(), "O instrumento convocatório");
        if (!direta && instrumentoConvocatorio != 1) {
            throw new RegraNegocioException("Licitação é divulgada por edital.");
        }
        this.modoDisputa = Textos.exigir(d.modoDisputa(), "O modo de disputa");
        this.criterioJulgamento = Textos.exigir(d.criterioJulgamento(), "O critério de julgamento");
        this.amparoLegal = Textos.exigir(d.amparoLegal(), "O amparo legal");
        this.srp = Boolean.TRUE.equals(d.srp());
        this.numeroCompra = Textos.opcional(d.numeroCompra(), 50, "O número do edital ou aviso");
        this.dataAberturaProposta = d.dataAberturaProposta();
        this.dataEncerramentoProposta = d.dataEncerramentoProposta();
        if (dataAberturaProposta != null && dataEncerramentoProposta != null
                && !dataEncerramentoProposta.isAfter(dataAberturaProposta)) {
            throw new RegraNegocioException("O encerramento das propostas deve ser depois da abertura.");
        }
        this.linkSistemaOrigem = Textos.opcional(d.linkSistemaOrigem(), 512, "O endereço do sistema de origem");
        this.justificativaPresencial = Textos.opcional(d.justificativaPresencial(), 512, "A justificativa da forma presencial");
        if ((modalidade == 5 || modalidade == 7) && justificativaPresencial == null) {
            throw new RegraNegocioException("Licitação presencial exige justificativa (art. 17, §2º).");
        }
        this.agenteContratacao = Textos.opcional(d.agenteContratacao(), 200, "O agente de contratação ou pregoeiro");
        this.equipeApoio = Textos.opcional(d.equipeApoio(), 1000, "A equipe de apoio");
        this.justificativaForaPca = Textos.opcional(d.justificativaForaPca(), 2000, "A justificativa de contratação fora do PCA");
        if (pncpSequencial != null) {
            pncpPendente = true;
        }
    }

    public void alterarPreparatoria(DadosPreparatoria d, LocalDate hoje) {
        exigirAlteravel();
        this.parecerJuridicoData = d.parecerJuridicoData();
        if (parecerJuridicoData != null && parecerJuridicoData.isAfter(hoje)) {
            throw new RegraNegocioException("A data do parecer jurídico não pode ser futura.");
        }
        this.parecerJuridicoConclusao = d.parecerJuridicoConclusao();
        if ((parecerJuridicoData == null) != (parecerJuridicoConclusao == null)) {
            throw new RegraNegocioException("Informe a data e a conclusão do parecer jurídico.");
        }
        this.parecerJuridicoObservacao = Textos.opcional(d.parecerJuridicoObservacao(), 2000, "A observação do parecer");
        this.disponibilidadeOrcamentaria = Textos.opcional(d.disponibilidadeOrcamentaria(), 1000,
                "A disponibilidade orçamentária");
        this.autorizacaoData = d.autorizacaoData();
        if (autorizacaoData != null && autorizacaoData.isAfter(hoje)) {
            throw new RegraNegocioException("A data da autorização não pode ser futura.");
        }
        this.autorizacaoAutoridade = Textos.opcional(d.autorizacaoAutoridade(), 200, "A autoridade que autorizou");
    }

    /** Fases que ainda podem vir depois da atual (para escolher a próxima). */
    public List<Fase> proximasFases() {
        if (situacao != SituacaoProcesso.EM_ANDAMENTO) {
            return List.of();
        }
        List<Fase> seq = Fase.sequencia(forma);
        int i = seq.indexOf(fase);
        return i < 0 ? List.of() : seq.subList(i + 1, seq.size());
    }

    /**
     * Passa para a fase escolhida. As pendências da fase preparatória são conferidas pelo serviço, que
     * tem acesso aos itens e documentos.
     */
    public void avancar(Fase nova) {
        exigirEmAndamento();
        if (!proximasFases().contains(nova)) {
            throw new RegraNegocioException("O processo não pode ir de “" + fase.nome(forma) + "” para “"
                    + (nova == null ? "?" : nova.nome(forma)) + "”.");
        }
        this.fase = nova;
    }

    /**
     * Volta uma fase (ex.: recurso que anula o julgamento). Só o Administrador Geral volta para a preparatória depois
     * de publicado ou volta um processo encerrado, que com isso é reaberto.
     */
    public void voltar(Fase anterior) {
        boolean encerrado = situacao.encerrada();
        if (!encerrado) {
            exigirEmAndamento();
        }
        List<Fase> seq = Fase.sequencia(forma);
        if (anterior == null || seq.indexOf(anterior) < 0 || !encerrado && seq.indexOf(anterior) >= seq.indexOf(fase)) {
            throw new RegraNegocioException("Escolha uma fase anterior à atual.");
        }
        if (encerrado) {
            String esta = "O processo " + numeroAno() + " já foi encerrado (" + situacao.name().toLowerCase() + ")";
            Liberacao.exigir(Trava.LICITACAO_ENCERRADA, Trava.LICITACAO_ENCERRADA.area(), esta + " e não pode ser reaberto.",
                    esta + ". Ele será reaberto na fase “" + anterior.nome(forma) + "” e volta a ficar em andamento. O "
                            + "resultado dos itens continua como está até ser alterado.");
        }
        if (anterior == Fase.PREPARATORIA && pncpSequencial != null) {
            Liberacao.exigir(Trava.PNCP_PUBLICADO, Trava.PNCP_PUBLICADO.area(),
                    "A contratação já foi publicada no PNCP: não volta para a fase preparatória.",
                    "A contratação já foi publicada no PNCP e continua lá. O GRP só volta a enviar alterações depois que o "
                            + "processo sair de novo da fase preparatória.");
        }
        this.fase = anterior;
        if (encerrado) {
            this.situacao = SituacaoProcesso.EM_ANDAMENTO;
            this.motivoSituacao = null;
            this.dataHomologacao = null;
            marcarPendente();
        }
    }

    public void suspender(String motivo) {
        exigirEmAndamento();
        this.motivoSituacao = Textos.obrigatorio(motivo, 1000, "O motivo da suspensão");
        this.situacao = SituacaoProcesso.SUSPENSA;
        marcarPendente();
    }

    public void retomar() {
        if (situacao != SituacaoProcesso.SUSPENSA) {
            throw new RegraNegocioException("O processo não está suspenso.");
        }
        this.situacao = SituacaoProcesso.EM_ANDAMENTO;
        this.motivoSituacao = null;
        marcarPendente();
    }

    /** Encerra o processo: homologado, deserto, fracassado, revogado ou anulado. Conferências no serviço. */
    public void encerrar(SituacaoProcesso nova, String motivo, LocalDate data, LocalDate hoje) {
        if (situacao.encerrada()) {
            throw new RegraNegocioException("O processo já está encerrado.");
        }
        if (nova == null || !nova.encerrada()) {
            throw new RegraNegocioException("Escolha como o processo termina.");
        }
        if (nova == SituacaoProcesso.HOMOLOGADA && fase != Fase.HOMOLOGACAO) {
            throw new RegraNegocioException("Leve o processo à fase “" + Fase.HOMOLOGACAO.nome(forma) + "” antes de homologar.");
        }
        if ((nova == SituacaoProcesso.DESERTA || nova == SituacaoProcesso.FRACASSADA) && fase == Fase.PREPARATORIA) {
            throw new RegraNegocioException("Um processo só fica deserto ou fracassado depois de divulgado.");
        }
        LocalDate quando = Textos.exigir(data, "A data");
        if (quando.isAfter(hoje)) {
            throw new RegraNegocioException("A data não pode ser futura.");
        }
        String m = Textos.opcional(motivo, 1000, "O motivo");
        if (nova != SituacaoProcesso.HOMOLOGADA && m == null) {
            throw new RegraNegocioException("Informe o motivo (" + nova.name().toLowerCase() + ").");
        }
        this.motivoSituacao = m;
        this.situacao = nova;
        this.dataHomologacao = quando;
        this.fase = Fase.ENCERRADA;
        marcarPendente();
    }

    private void marcarPendente() {
        if (pncpSequencial != null) {
            pncpPendente = true;
        }
    }

    public void publicadoNoPncp(int anoPncp, int sequencial) {
        this.pncpAno = (short) anoPncp;
        this.pncpSequencial = sequencial;
        this.pncpEnviadoEm = Instant.now();
        this.pncpPendente = false;
    }

    /** A publicação não existe mais no PNCP: a próxima publica tudo de novo. */
    public void retiradoDoPncp() {
        this.pncpAno = null;
        this.pncpSequencial = null;
        this.pncpEnviadoEm = null;
        this.pncpPendente = false;
    }

    /** O processo mudou enquanto era enviado: os dados novos ainda precisam ir. */
    public void alteradoDuranteEnvio() {
        this.pncpPendente = true;
    }

    public void sincronizadoNoPncp() {
        this.pncpEnviadoEm = Instant.now();
        this.pncpPendente = false;
    }

    public boolean publicado() {
        return pncpSequencial != null;
    }

    /** Número de controle do PNCP: CNPJ-1-sequencial/ano (o "1" indica contratação). */
    public String numeroControlePncp(String cnpj) {
        return pncpSequencial == null || cnpj == null ? null
                : cnpj + "-1-" + String.format("%06d", pncpSequencial) + "/" + pncpAno;
    }

    public String numeroAno() {
        return String.format("%03d", numero) + "/" + ano;
    }

    public UnidadeGestora getUnidadeGestora() {
        return unidadeGestora;
    }

    public int getAno() {
        return ano;
    }

    public int getNumero() {
        return numero;
    }

    public String getProcessoAdministrativo() {
        return processoAdministrativo;
    }

    public Forma getForma() {
        return forma;
    }

    public String getObjeto() {
        return objeto;
    }

    public String getInformacaoComplementar() {
        return informacaoComplementar;
    }

    public int getModalidade() {
        return modalidade;
    }

    public int getInstrumentoConvocatorio() {
        return instrumentoConvocatorio;
    }

    public int getModoDisputa() {
        return modoDisputa;
    }

    public int getCriterioJulgamento() {
        return criterioJulgamento;
    }

    public int getAmparoLegal() {
        return amparoLegal;
    }

    public boolean isSrp() {
        return srp;
    }

    public String getNumeroCompra() {
        return numeroCompra;
    }

    public LocalDateTime getDataAberturaProposta() {
        return dataAberturaProposta;
    }

    public LocalDateTime getDataEncerramentoProposta() {
        return dataEncerramentoProposta;
    }

    public String getLinkSistemaOrigem() {
        return linkSistemaOrigem;
    }

    public String getJustificativaPresencial() {
        return justificativaPresencial;
    }

    public String getAgenteContratacao() {
        return agenteContratacao;
    }

    public String getEquipeApoio() {
        return equipeApoio;
    }

    public String getJustificativaForaPca() {
        return justificativaForaPca;
    }

    public LocalDate getParecerJuridicoData() {
        return parecerJuridicoData;
    }

    public ConclusaoParecer getParecerJuridicoConclusao() {
        return parecerJuridicoConclusao;
    }

    public String getParecerJuridicoObservacao() {
        return parecerJuridicoObservacao;
    }

    public String getDisponibilidadeOrcamentaria() {
        return disponibilidadeOrcamentaria;
    }

    public LocalDate getAutorizacaoData() {
        return autorizacaoData;
    }

    public String getAutorizacaoAutoridade() {
        return autorizacaoAutoridade;
    }

    public Fase getFase() {
        return fase;
    }

    public SituacaoProcesso getSituacao() {
        return situacao;
    }

    public String getMotivoSituacao() {
        return motivoSituacao;
    }

    public LocalDate getDataHomologacao() {
        return dataHomologacao;
    }

    public Short getPncpAno() {
        return pncpAno;
    }

    public Integer getPncpSequencial() {
        return pncpSequencial;
    }

    public Instant getPncpEnviadoEm() {
        return pncpEnviadoEm;
    }

    public boolean isPncpPendente() {
        return pncpPendente;
    }
}
