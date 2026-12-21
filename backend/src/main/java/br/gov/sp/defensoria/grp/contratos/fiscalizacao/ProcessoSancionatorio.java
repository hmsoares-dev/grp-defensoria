package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ProcessoAdministrativo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Processo administrativo de responsabilização da contratada (Lei 14.133/2021, arts. 155 a 163 e 166):
 * instauração, notificação para defesa, decisão, recurso, efeitos da sanção, cobrança da multa e registro
 * no CEIS/CNEP. A fase é calculada pelas datas preenchidas.
 */
@Entity
@Table(schema = "contratos", name = "processo_sancionatorio")
public class ProcessoSancionatorio extends EntidadeAuditavel {

    /** Prazo de defesa (arts. 157 e 158), de recurso (art. 166) e de registro no CEIS/CNEP (art. 161), em dias úteis. */
    public static final int DIAS_UTEIS_PRAZO = 15;

    /** Infrações do art. 155. */
    public enum Infracao {
        I("dar causa à inexecução parcial do contrato"),
        II("dar causa à inexecução parcial do contrato que cause grave dano à Administração, ao funcionamento dos serviços públicos ou ao interesse coletivo"),
        III("dar causa à inexecução total do contrato"),
        IV("deixar de entregar a documentação exigida para o certame"),
        V("não manter a proposta, salvo por fato superveniente devidamente justificado"),
        VI("não celebrar o contrato ou não entregar a documentação exigida para a contratação, quando convocado no prazo de validade da proposta"),
        VII("ensejar o retardamento da execução ou da entrega do objeto sem motivo justificado"),
        VIII("apresentar declaração ou documentação falsa, ou prestar declaração falsa durante a licitação ou a execução do contrato"),
        IX("fraudar a licitação ou praticar ato fraudulento na execução do contrato"),
        X("comportar-se de modo inidôneo ou cometer fraude de qualquer natureza"),
        XI("praticar atos ilícitos com vistas a frustrar os objetivos da licitação"),
        XII("praticar ato lesivo previsto no art. 5º da Lei nº 12.846/2013");

        private final String descricao;

        Infracao(String descricao) {
            this.descricao = descricao;
        }

        public String descricao() {
            return descricao;
        }
    }

    /** Sanções do art. 156. */
    public enum Sancao {
        ADVERTENCIA("Advertência"), MULTA("Multa"), IMPEDIMENTO("Impedimento de licitar e contratar"),
        INIDONEIDADE("Declaração de inidoneidade");

        private final String nome;

        Sancao(String nome) {
            this.nome = nome;
        }

        public String nome() {
            return nome;
        }
    }

    public enum Decisao {
        APLICADA, ARQUIVADA
    }

    public enum ResultadoRecurso {
        PROVIDO, PARCIALMENTE_PROVIDO, NAO_PROVIDO
    }

    public enum FormaCobranca {
        DESCONTO_PAGAMENTO, GARANTIA, GUIA_RECOLHIMENTO, COBRANCA_JUDICIAL
    }

    public enum SituacaoMulta {
        A_RECOLHER, DESCONTADA, PAGA, DIVIDA_ATIVA
    }

    /** Fase do processo, calculada pelas datas. */
    public enum Fase {
        INSTAURADO("Instaurado (falta notificar)"),
        AGUARDANDO_DEFESA("Aguardando defesa"),
        AGUARDANDO_DECISAO("Aguardando decisão"),
        PRAZO_RECURSO("Decidido, no prazo de recurso"),
        EM_RECURSO("Em recurso"),
        CONCLUIDO("Concluído"),
        ARQUIVADO("Arquivado");

        private final String nome;

        Fase(String nome) {
            this.nome = nome;
        }

        public String nome() {
            return nome;
        }
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    @Column(name = "processo_administrativo", length = 30)
    private String processoAdministrativo;

    @Column(name = "data_abertura", nullable = false)
    private LocalDate dataAbertura;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 5)
    private Infracao infracao;

    @Enumerated(EnumType.STRING)
    @Column(name = "sancao_proposta", nullable = false, length = 15)
    private Sancao sancaoProposta;

    @Column(name = "descricao_fatos", nullable = false, length = 4000)
    private String descricaoFatos;

    @Column(name = "data_notificacao")
    private LocalDate dataNotificacao;

    @Column(name = "data_defesa")
    private LocalDate dataDefesa;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Decisao decisao;

    @Column(name = "data_decisao")
    private LocalDate dataDecisao;

    @Column(name = "fundamento_decisao", length = 4000)
    private String fundamentoDecisao;

    @Enumerated(EnumType.STRING)
    @Column(name = "sancao_aplicada", length = 15)
    private Sancao sancaoAplicada;

    @Column(name = "valor_multa", precision = 15, scale = 2)
    private BigDecimal valorMulta;

    @Column(name = "prazo_meses")
    private Short prazoMeses;

    @Column(name = "data_inicio_efeitos")
    private LocalDate dataInicioEfeitos;

    @Column(name = "data_fim_efeitos")
    private LocalDate dataFimEfeitos;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(name = "data_intimacao_decisao")
    private LocalDate dataIntimacaoDecisao;

    @Column(name = "data_recurso")
    private LocalDate dataRecurso;

    @Enumerated(EnumType.STRING)
    @Column(name = "resultado_recurso", length = 25)
    private ResultadoRecurso resultadoRecurso;

    @Column(name = "data_julgamento_recurso")
    private LocalDate dataJulgamentoRecurso;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_cobranca_multa", length = 25)
    private FormaCobranca formaCobrancaMulta;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao_multa", length = 25)
    private SituacaoMulta situacaoMulta;

    @Column(name = "data_registro_cadastro")
    private LocalDate dataRegistroCadastro;

    @Column(length = 2000)
    private String observacao;

    public record Dados(Fornecedor fornecedor, String processoAdministrativo, LocalDate dataAbertura, Infracao infracao,
                        Sancao sancaoProposta, String descricaoFatos, LocalDate dataNotificacao, LocalDate dataDefesa,
                        Decisao decisao, LocalDate dataDecisao, String fundamentoDecisao, Sancao sancaoAplicada,
                        BigDecimal valorMulta, Integer prazoMeses, LocalDate dataInicioEfeitos,
                        LocalDate dataPublicacao, LocalDate dataIntimacaoDecisao, LocalDate dataRecurso,
                        ResultadoRecurso resultadoRecurso, LocalDate dataJulgamentoRecurso,
                        FormaCobranca formaCobrancaMulta, SituacaoMulta situacaoMulta,
                        LocalDate dataRegistroCadastro, String observacao) {
    }

    protected ProcessoSancionatorio() {
    }

    ProcessoSancionatorio(Contrato contrato, Dados d, LocalDate hoje) {
        this.contrato = contrato;
        definir(d, hoje);
    }

    void alterar(Dados d, LocalDate hoje) {
        definir(d, hoje);
    }

    private void definir(Dados d, LocalDate hoje) {
        if (contrato.getFornecedores().stream().noneMatch(f -> f.getId().equals(d.fornecedor().getId()))) {
            throw new RegraNegocioException("O fornecedor precisa ser um dos contratados deste contrato.");
        }
        String processo = d.processoAdministrativo() == null || d.processoAdministrativo().isBlank() ? null
                : ProcessoAdministrativo.exigirValido(d.processoAdministrativo());
        for (LocalDate data : new LocalDate[] {d.dataAbertura(), d.dataNotificacao(), d.dataDefesa(), d.dataDecisao(),
                d.dataPublicacao(), d.dataIntimacaoDecisao(), d.dataRecurso(), d.dataJulgamentoRecurso(),
                d.dataRegistroCadastro()}) {
            if (data != null && data.isAfter(hoje)) {
                throw new RegraNegocioException("As datas do processo não podem ser futuras (só o início dos efeitos pode).");
            }
        }
        ordem(d.dataNotificacao(), d.dataAbertura(), "A notificação não pode ser anterior à abertura do processo.");
        ordem(d.dataDefesa(), d.dataNotificacao(), "A defesa não pode ser anterior à notificação.");
        if (d.dataDefesa() != null && d.dataNotificacao() == null) {
            throw new RegraNegocioException("Informe a data da notificação antes da defesa.");
        }
        validarDecisao(d);
        this.fornecedor = d.fornecedor();
        this.processoAdministrativo = processo;
        this.dataAbertura = d.dataAbertura();
        this.infracao = d.infracao();
        this.sancaoProposta = d.sancaoProposta();
        this.descricaoFatos = d.descricaoFatos().trim();
        this.dataNotificacao = d.dataNotificacao();
        this.dataDefesa = d.dataDefesa();
        this.decisao = d.decisao();
        boolean decidido = d.decisao() != null;
        boolean aplicada = d.decisao() == Decisao.APLICADA;
        this.dataDecisao = decidido ? d.dataDecisao() : null;
        this.fundamentoDecisao = decidido ? vazio(d.fundamentoDecisao()) : null;
        this.sancaoAplicada = aplicada ? d.sancaoAplicada() : null;
        this.valorMulta = aplicada ? d.valorMulta() : null;
        boolean comPrazo = aplicada && (d.sancaoAplicada() == Sancao.IMPEDIMENTO || d.sancaoAplicada() == Sancao.INIDONEIDADE);
        this.prazoMeses = comPrazo ? d.prazoMeses().shortValue() : null;
        this.dataInicioEfeitos = comPrazo ? d.dataInicioEfeitos() : null;
        this.dataFimEfeitos = comPrazo && d.dataInicioEfeitos() != null
                ? d.dataInicioEfeitos().plusMonths(d.prazoMeses()).minusDays(1) : null;
        this.dataPublicacao = aplicada ? d.dataPublicacao() : null;
        this.dataIntimacaoDecisao = decidido ? d.dataIntimacaoDecisao() : null;
        this.dataRecurso = decidido ? d.dataRecurso() : null;
        this.resultadoRecurso = decidido && d.dataRecurso() != null ? d.resultadoRecurso() : null;
        this.dataJulgamentoRecurso = this.resultadoRecurso != null ? d.dataJulgamentoRecurso() : null;
        boolean comMulta = this.valorMulta != null;
        this.formaCobrancaMulta = comMulta ? d.formaCobrancaMulta() : null;
        this.situacaoMulta = comMulta ? (d.situacaoMulta() == null ? SituacaoMulta.A_RECOLHER : d.situacaoMulta()) : null;
        this.dataRegistroCadastro = aplicada ? d.dataRegistroCadastro() : null;
        this.observacao = vazio(d.observacao());
    }

    private void validarDecisao(Dados d) {
        if (d.decisao() == null) {
            return;
        }
        if (d.dataDecisao() == null) {
            throw new RegraNegocioException("Informe a data da decisão.");
        }
        ordem(d.dataDecisao(), d.dataAbertura(), "A decisão não pode ser anterior à abertura do processo.");
        if (d.decisao() == Decisao.APLICADA) {
            if (d.dataNotificacao() == null) {
                throw new RegraNegocioException("Só é possível aplicar sanção depois de notificar a contratada para a defesa "
                        + "(contraditório e ampla defesa, arts. 157 e 158).");
            }
            ordem(d.dataDecisao(), d.dataNotificacao(), "A decisão não pode ser anterior à notificação.");
            if (d.sancaoAplicada() == null) {
                throw new RegraNegocioException("Informe a sanção aplicada.");
            }
            validarMulta(d);
            validarPrazo(d);
        }
        ordem(d.dataIntimacaoDecisao(), d.dataDecisao(), "A intimação não pode ser anterior à decisão.");
        if (d.dataRecurso() != null) {
            ordem(d.dataRecurso(), d.dataIntimacaoDecisao() != null ? d.dataIntimacaoDecisao() : d.dataDecisao(),
                    "O recurso não pode ser anterior à intimação da decisão.");
        }
        if (d.resultadoRecurso() != null && d.dataRecurso() != null && d.dataJulgamentoRecurso() == null) {
            throw new RegraNegocioException("Informe a data do julgamento do recurso.");
        }
        ordem(d.dataJulgamentoRecurso(), d.dataRecurso(), "O julgamento não pode ser anterior ao recurso.");
    }

    /**
     * Multa: o valor sai do contrato e da decisão do processo (pode acompanhar as demais sanções, art. 156, §7º).
     * Fora de 0,5% a 30% do valor do contrato (art. 156, §3º) só gera aviso.
     */
    private void validarMulta(Dados d) {
        if (d.sancaoAplicada() == Sancao.MULTA && d.valorMulta() == null) {
            throw new RegraNegocioException("Informe o valor da multa.");
        }
        if (d.valorMulta() == null) {
            return;
        }
        if (d.formaCobrancaMulta() == null) {
            throw new RegraNegocioException("Informe como a multa será cobrada.");
        }
        if (d.formaCobrancaMulta() == FormaCobranca.DESCONTO_PAGAMENTO && !contrato.isDescontoMultaFaturamento()) {
            throw new RegraNegocioException("O contrato não prevê desconto da multa no faturamento. Marque a previsão "
                    + "contratual na aba Sanções ou escolha outra forma de cobrança.");
        }
    }

    /** Impedimento: até 3 anos (art. 156, §4º); inidoneidade: de 3 a 6 anos (art. 156, §5º). */
    private static void validarPrazo(Dados d) {
        if (d.sancaoAplicada() == Sancao.IMPEDIMENTO || d.sancaoAplicada() == Sancao.INIDONEIDADE) {
            if (d.prazoMeses() == null) {
                throw new RegraNegocioException("Informe o prazo da sanção em meses.");
            }
            if (d.sancaoAplicada() == Sancao.IMPEDIMENTO && (d.prazoMeses() < 1 || d.prazoMeses() > 36)) {
                throw new RegraNegocioException("O impedimento de licitar e contratar é de no máximo 3 anos (36 meses), art. 156, §4º.");
            }
            if (d.sancaoAplicada() == Sancao.INIDONEIDADE && (d.prazoMeses() < 36 || d.prazoMeses() > 72)) {
                throw new RegraNegocioException("A declaração de inidoneidade é de 3 a 6 anos (36 a 72 meses), art. 156, §5º.");
            }
        }
    }

    private static void ordem(LocalDate depois, LocalDate antes, String mensagem) {
        if (depois != null && antes != null && depois.isBefore(antes)) {
            throw new RegraNegocioException(mensagem);
        }
    }

    private static String vazio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    // ---------- Prazos e fase ----------

    public LocalDate prazoDefesa() {
        return DiasUteis.somar(dataNotificacao, DIAS_UTEIS_PRAZO);
    }

    public LocalDate prazoRecurso() {
        return decisao == null ? null
                : DiasUteis.somar(dataIntimacaoDecisao, DIAS_UTEIS_PRAZO);
    }

    public LocalDate prazoRegistroCadastro() {
        return decisao == Decisao.APLICADA ? DiasUteis.somar(dataDecisao, DIAS_UTEIS_PRAZO) : null;
    }

    public Fase fase(LocalDate hoje) {
        if (decisao == Decisao.ARQUIVADA) {
            return Fase.ARQUIVADO;
        }
        if (decisao == Decisao.APLICADA) {
            if (dataRecurso != null) {
                return resultadoRecurso == null ? Fase.EM_RECURSO
                        : resultadoRecurso == ResultadoRecurso.PROVIDO ? Fase.ARQUIVADO : Fase.CONCLUIDO;
            }
            LocalDate prazo = prazoRecurso();
            return prazo == null || !prazo.isBefore(hoje) ? Fase.PRAZO_RECURSO : Fase.CONCLUIDO;
        }
        if (dataNotificacao == null) {
            return Fase.INSTAURADO;
        }
        return dataDefesa == null && !prazoDefesa().isBefore(hoje) ? Fase.AGUARDANDO_DEFESA : Fase.AGUARDANDO_DECISAO;
    }

    /** Sanção em vigor (decisão aplicada e não revertida). */
    public boolean sancaoEmVigor() {
        return decisao == Decisao.APLICADA && resultadoRecurso != ResultadoRecurso.PROVIDO;
    }

    /** Multa fora de 0,5% a 30% do valor original do contrato (art. 156, §3º): só aviso. */
    public boolean multaForaDaFaixaLegal() {
        if (valorMulta == null) {
            return false;
        }
        BigDecimal base = contrato.getValorOriginal();
        BigDecimal minimo = base.multiply(new BigDecimal("0.005")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal maximo = base.multiply(new BigDecimal("0.30")).setScale(2, RoundingMode.HALF_UP);
        return valorMulta.compareTo(minimo) < 0 || valorMulta.compareTo(maximo) > 0;
    }

    /** Situação da multa pelo que já foi lançado nos atestes: quitada ao descontar tudo, a recolher enquanto houver saldo. */
    void atualizarDescontado(BigDecimal descontado) {
        if (formaCobrancaMulta != FormaCobranca.DESCONTO_PAGAMENTO || valorMulta == null) {
            return;
        }
        if (situacaoMulta == SituacaoMulta.A_RECOLHER || situacaoMulta == SituacaoMulta.DESCONTADA) {
            situacaoMulta = descontado.compareTo(valorMulta) >= 0 ? SituacaoMulta.DESCONTADA : SituacaoMulta.A_RECOLHER;
        }
    }

    /** Multa aplicada que ainda deve ser descontada dos próximos pagamentos. */
    public boolean multaADescontar() {
        return sancaoEmVigor() && valorMulta != null && situacaoMulta == SituacaoMulta.A_RECOLHER
                && formaCobrancaMulta == FormaCobranca.DESCONTO_PAGAMENTO;
    }

    /** Avisos de prazo para a tela (defesa vencida sem decisão, recurso, registro no CEIS/CNEP). */
    public List<String> pendencias(LocalDate hoje, BigDecimal saldoMulta) {
        List<String> p = new ArrayList<>();
        if (multaForaDaFaixaLegal()) {
            p.add("Atenção: a multa está fora de 0,5% a 30% do valor do contrato (art. 156, §3º). Confira a previsão contratual.");
        }
        if (dataNotificacao == null && decisao == null) {
            p.add("Notificar a contratada para apresentar defesa em " + DIAS_UTEIS_PRAZO + " dias úteis.");
        }
        Fase f = fase(hoje);
        if (f == Fase.AGUARDANDO_DECISAO) {
            p.add(dataDefesa != null ? "Defesa apresentada: falta a decisão." : "Prazo de defesa vencido em "
                    + Formatos.data(prazoDefesa()) + ": falta a decisão.");
        }
        if (decisao == Decisao.APLICADA && dataIntimacaoDecisao == null) {
            p.add("Intimar a contratada da decisão (abre o prazo de recurso de " + DIAS_UTEIS_PRAZO + " dias úteis).");
        }
        if (decisao == Decisao.APLICADA && dataPublicacao == null && sancaoAplicada != Sancao.ADVERTENCIA) {
            p.add("Publicar a decisão no DOE.");
        }
        if (sancaoEmVigor() && dataRegistroCadastro == null) {
            LocalDate prazo = prazoRegistroCadastro();
            p.add("Registrar a sanção no CEIS/CNEP até " + Formatos.data(prazo) + " (art. 161)"
                    + (prazo.isBefore(hoje) ? " — prazo vencido." : "."));
        }
        if (multaADescontar() && saldoMulta.signum() > 0) {
            p.add("Lançar o desconto da multa no ateste da próxima fatura: faltam " + Formatos.moeda(saldoMulta)
                    + (saldoMulta.compareTo(valorMulta) < 0 ? " de " + Formatos.moeda(valorMulta) : "") + ".");
        }
        return p;
    }

    public Contrato getContrato() { return contrato; }
    public Fornecedor getFornecedor() { return fornecedor; }
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public LocalDate getDataAbertura() { return dataAbertura; }
    public Infracao getInfracao() { return infracao; }
    public Sancao getSancaoProposta() { return sancaoProposta; }
    public String getDescricaoFatos() { return descricaoFatos; }
    public LocalDate getDataNotificacao() { return dataNotificacao; }
    public LocalDate getDataDefesa() { return dataDefesa; }
    public Decisao getDecisao() { return decisao; }
    public LocalDate getDataDecisao() { return dataDecisao; }
    public String getFundamentoDecisao() { return fundamentoDecisao; }
    public Sancao getSancaoAplicada() { return sancaoAplicada; }
    public BigDecimal getValorMulta() { return valorMulta; }
    public Short getPrazoMeses() { return prazoMeses; }
    public LocalDate getDataInicioEfeitos() { return dataInicioEfeitos; }
    public LocalDate getDataFimEfeitos() { return dataFimEfeitos; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public LocalDate getDataIntimacaoDecisao() { return dataIntimacaoDecisao; }
    public LocalDate getDataRecurso() { return dataRecurso; }
    public ResultadoRecurso getResultadoRecurso() { return resultadoRecurso; }
    public LocalDate getDataJulgamentoRecurso() { return dataJulgamentoRecurso; }
    public FormaCobranca getFormaCobrancaMulta() { return formaCobrancaMulta; }
    public SituacaoMulta getSituacaoMulta() { return situacaoMulta; }
    public LocalDate getDataRegistroCadastro() { return dataRegistroCadastro; }
    public String getObservacao() { return observacao; }
}
