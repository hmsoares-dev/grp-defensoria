package br.gov.sp.defensoria.grp.obras.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Boletim de medição da obra: quantidades executadas de cada item da planilha contratada em um período.
 * Nasce em rascunho; aprovada (Gestor/Administrador) fica travada e entra no realizado do cronograma.
 */
@Entity
@Table(schema = "obras", name = "medicao")
public class Medicao extends EntidadeAuditavel {

    public enum Situacao { RASCUNHO, APROVADA }

    @Column(name = "obra_id", nullable = false, updatable = false)
    private Long obraId;

    @Column(nullable = false, updatable = false)
    private int numero;

    @Column(name = "periodo_inicio", nullable = false)
    private LocalDate periodoInicio;

    @Column(name = "periodo_fim", nullable = false)
    private LocalDate periodoFim;

    @Column(length = 2000)
    private String observacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Situacao situacao = Situacao.RASCUNHO;

    @Column(name = "aprovada_em")
    private Instant aprovadaEm;

    @Column(name = "aprovada_por", length = 100)
    private String aprovadaPor;

    @OneToMany(mappedBy = "medicao", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ItemMedicao> itens = new ArrayList<>();

    protected Medicao() {
    }

    public Medicao(Long obraId, int numero) {
        this.obraId = obraId;
        this.numero = numero;
    }

    /** Troca período, observação e quantidades (itens com quantidade zero ou vazia ficam de fora). */
    public void alterar(LocalDate inicio, LocalDate fim, String observacao, Map<Long, BigDecimal> quantidades) {
        exigirRascunho();
        if (inicio == null || fim == null) {
            throw new RegraNegocioException("Informe o início e o fim do período medido.");
        }
        if (fim.isBefore(inicio)) {
            throw new RegraNegocioException("O fim do período não pode ser antes do início.");
        }
        if (fim.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("O fim do período medido não pode ser uma data futura.");
        }
        String obs = observacao == null || observacao.isBlank() ? null : observacao.trim();
        if (obs != null && obs.length() > 2000) {
            throw new RegraNegocioException("A observação tem no máximo 2.000 caracteres.");
        }
        this.periodoInicio = inicio;
        this.periodoFim = fim;
        this.observacao = obs;
        Map<Long, BigDecimal> novas = new java.util.LinkedHashMap<>();
        quantidades.forEach((item, q) -> {
            if (q == null || q.signum() == 0) {
                return;
            }
            if (q.signum() < 0) {
                throw new RegraNegocioException("A quantidade medida não pode ser negativa.");
            }
            if (q.stripTrailingZeros().scale() > 2) {
                throw new RegraNegocioException("A quantidade medida tem no máximo 2 casas decimais.");
            }
            novas.put(item, q);
        });
        // atualiza no lugar (o Hibernate grava inclusões antes das remoções; trocar tudo quebraria a chave única)
        itens.removeIf(i -> !novas.containsKey(i.getItemPlanilhaId()));
        for (ItemMedicao i : itens) {
            i.setQuantidade(novas.remove(i.getItemPlanilhaId()));
        }
        novas.forEach((item, q) -> itens.add(new ItemMedicao(this, item, q)));
    }

    public void aprovar(String usuario) {
        exigirRascunho();
        if (itens.isEmpty()) {
            throw new RegraNegocioException("A medição não tem nenhuma quantidade medida.");
        }
        this.situacao = Situacao.APROVADA;
        this.aprovadaEm = Instant.now();
        this.aprovadaPor = usuario;
    }

    public void reabrir() {
        if (situacao != Situacao.APROVADA) {
            throw new RegraNegocioException("Só uma medição aprovada pode ser reaberta.");
        }
        this.situacao = Situacao.RASCUNHO;
        this.aprovadaEm = null;
        this.aprovadaPor = null;
    }

    public void exigirRascunho() {
        if (situacao != Situacao.RASCUNHO) {
            throw new RegraNegocioException("A medição " + numero + " já foi aprovada e não pode ser alterada.");
        }
    }

    public boolean aprovada() {
        return situacao == Situacao.APROVADA;
    }

    public Long getObraId() {
        return obraId;
    }

    public int getNumero() {
        return numero;
    }

    public LocalDate getPeriodoInicio() {
        return periodoInicio;
    }

    public LocalDate getPeriodoFim() {
        return periodoFim;
    }

    public String getObservacao() {
        return observacao;
    }

    public Situacao getSituacao() {
        return situacao;
    }

    public Instant getAprovadaEm() {
        return aprovadaEm;
    }

    public String getAprovadaPor() {
        return aprovadaPor;
    }

    public List<ItemMedicao> getItens() {
        return itens;
    }
}
