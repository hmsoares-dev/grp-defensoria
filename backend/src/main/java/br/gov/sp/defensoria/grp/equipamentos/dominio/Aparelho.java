package br.gov.sp.defensoria.grp.equipamentos.dominio;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Celular ou modem institucional, com a linha que está nele hoje e todas as entregas já feitas. */
@Entity
@Table(schema = "equipamentos", name = "aparelho")
public class Aparelho extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private EspecieAparelho especie;

    @Column(nullable = false, length = 150)
    private String modelo;

    @Column(nullable = false, length = 15)
    private String imei;

    /** Aparelho com dois chips tem dois IMEIs. */
    @Column(length = 15)
    private String imei2;

    @Column(length = 14)
    private String linha;

    @Column(length = 30)
    private String operadora;

    @Column(length = 50)
    private String patrimonio;

    @Column(length = 100)
    private String contrato;

    @Column(length = 1000)
    private String observacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoAparelho situacao = SituacaoAparelho.DISPONIVEL;

    /** Por que o aparelho está nesta situação; vazio enquanto só é entregue e devolvido. */
    @Column(name = "motivo_situacao", length = 1000)
    private String motivoSituacao;

    @OneToMany(mappedBy = "aparelho", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<EntregaAparelho> entregas = new ArrayList<>();

    public record Dados(EspecieAparelho especie, String modelo, String imei, String imei2, String linha, String operadora,
                        String patrimonio, String contrato, String observacao) {
    }

    protected Aparelho() {
    }

    public Aparelho(Dados d, boolean confereImei) {
        if (d.especie() == null) {
            throw new RegraNegocioException("Informe se é celular ou modem.");
        }
        this.especie = d.especie();
        alterar(d, confereImei);
    }

    /** @param confereImei se o último algarismo do IMEI, que é de conferência, precisa bater */
    public final void alterar(Dados d, boolean confereImei) {
        this.modelo = Textos.obrigatorio(d.modelo(), 150, "O modelo");
        String novo = normalizarImei(d.imei(), confereImei);
        if (novo == null) {
            throw new RegraNegocioException("Informe o número do IMEI.");
        }
        this.imei = novo;
        this.imei2 = normalizarImei(d.imei2(), confereImei);
        if (novo.equals(imei2)) {
            throw new RegraNegocioException("O segundo IMEI é igual ao primeiro.");
        }
        this.linha = normalizarLinha(d.linha());
        this.operadora = Textos.opcional(d.operadora(), 30, "A operadora");
        this.patrimonio = Textos.opcional(d.patrimonio(), 50, "O número de patrimônio");
        this.contrato = Textos.opcional(d.contrato(), 100, "O contrato");
        this.observacao = Textos.opcional(d.observacao(), 1000, "A observação");
        entregaAberta().ifPresent(e -> e.trocarLinha(linha));
    }

    /** Só os algarismos. O IMEI tem 15, e o último confere os outros (algoritmo de Luhn). */
    static String normalizarImei(String digitado, boolean confere) {
        String n = digitado == null ? "" : digitado.replaceAll("[\\s./-]", "");
        if (n.isEmpty()) {
            return null;
        }
        if (!n.matches("\\d{15}")) {
            throw new RegraNegocioException("O IMEI tem 15 algarismos. Para ver o do aparelho, digite *#06# nele.");
        }
        if (confere) {
            int soma = 0;
            for (int i = 0; i < 15; i++) {
                int d = n.charAt(i) - '0';
                int v = i % 2 == 0 ? d : d * 2;
                soma += v > 9 ? v - 9 : v;
            }
            if (soma % 10 != 0) {
                throw new RegraNegocioException("O IMEI " + n + " não confere: algum algarismo foi digitado errado.");
            }
        }
        return n;
    }

    /** DDD e número. As linhas só de dados podem ter mais algarismos que as de voz. */
    static String normalizarLinha(String digitada) {
        String n = digitada == null ? "" : digitada.replaceAll("[\\s().-]", "");
        if (n.isEmpty()) {
            return null;
        }
        if (!n.matches("\\d{10,14}")) {
            throw new RegraNegocioException("Informe o número da linha com DDD, só com algarismos.");
        }
        return n;
    }

    public Optional<EntregaAparelho> entregaAberta() {
        return entregas.stream().filter(e -> e.getDesfecho() == null).findFirst();
    }

    public Optional<EntregaAparelho> ultimaEntrega() {
        return entregas.isEmpty() ? Optional.empty() : Optional.of(entregas.getLast());
    }

    public EntregaAparelho entregar(EntregaAparelho.Dados d) {
        if (situacao != SituacaoAparelho.DISPONIVEL) {
            throw new RegraNegocioException(situacao == SituacaoAparelho.EM_USO
                    ? "O aparelho está com " + entregaAberta().orElseThrow().getResponsavel() + ". Registre a devolução antes de entregar de novo."
                    : "Só o aparelho disponível pode ser entregue. Mude a situação dele antes.");
        }
        EntregaAparelho e = new EntregaAparelho(this, d);
        conferirOrdem(e);
        entregas.add(e);
        this.situacao = SituacaoAparelho.EM_USO;
        this.motivoSituacao = null;
        return e;
    }

    public void alterarEntrega(EntregaAparelho e, EntregaAparelho.Dados d) {
        e.alterar(d);
        conferirOrdem(e);
    }

    /** O aparelho não pode estar com duas pessoas no mesmo período. */
    private void conferirOrdem(EntregaAparelho e) {
        int i = entregas.indexOf(e);
        EntregaAparelho anterior = i == 0 || entregas.isEmpty() ? null : i < 0 ? entregas.getLast() : entregas.get(i - 1);
        if (anterior != null && e.getDataEntrega().isBefore(anterior.getDataDevolucao())) {
            throw new RegraNegocioException("A entrega não pode ser anterior à devolução feita por " + anterior.getResponsavel()
                    + ", em " + Textos.data(anterior.getDataDevolucao()) + ".");
        }
    }

    /** @param destino como o aparelho fica depois de devolvido; o extraviado não é escolhido, é o próprio desfecho */
    public void encerrarEntrega(EntregaAparelho e, EntregaAparelho.Devolucao d, SituacaoAparelho destino) {
        if (e.getDesfecho() != null) {
            throw new RegraNegocioException("Esta entrega já foi encerrada.");
        }
        SituacaoAparelho depois = d.desfecho() == EntregaAparelho.Desfecho.EXTRAVIADO ? SituacaoAparelho.EXTRAVIADO : destino;
        if (depois == null || depois == SituacaoAparelho.EM_USO
                || depois == SituacaoAparelho.EXTRAVIADO && d.desfecho() != EntregaAparelho.Desfecho.EXTRAVIADO) {
            throw new RegraNegocioException("Escolha como o aparelho fica: disponível, em manutenção ou baixado.");
        }
        e.encerrar(d);
        this.situacao = depois;
        this.motivoSituacao = depois == SituacaoAparelho.DISPONIVEL ? null : e.getObservacaoDevolucao();
    }

    /** Correção do que foi informado na devolução; a situação do aparelho não muda. */
    public void alterarDevolucao(EntregaAparelho e, EntregaAparelho.Devolucao d) {
        if (e.getDesfecho() == null) {
            throw new RegraNegocioException("A devolução ainda não foi registrada.");
        }
        if (d.desfecho() != e.getDesfecho()) {
            throw new RegraNegocioException("Para trocar devolução por extravio, cancele a devolução e registre de novo.");
        }
        int i = entregas.indexOf(e);
        if (i + 1 < entregas.size() && d.data() != null && d.data().isAfter(entregas.get(i + 1).getDataEntrega())) {
            throw new RegraNegocioException("A devolução não pode ser posterior à entrega seguinte, em "
                    + Textos.data(entregas.get(i + 1).getDataEntrega()) + ".");
        }
        e.encerrar(d);
    }

    /** Desfaz uma devolução registrada por engano: o aparelho volta para a mesma pessoa. */
    public void cancelarDevolucao(EntregaAparelho e) {
        exigirUltima(e);
        if (e.getDesfecho() == null) {
            throw new RegraNegocioException("A devolução ainda não foi registrada.");
        }
        e.reabrir();
        e.trocarLinha(linha);
        this.situacao = SituacaoAparelho.EM_USO;
        this.motivoSituacao = null;
    }

    /** Só para entrega registrada por engano. */
    public void excluirEntrega(EntregaAparelho e) {
        exigirUltima(e);
        if (e.getDesfecho() != null) {
            throw new RegraNegocioException("A entrega já foi encerrada e faz parte do histórico do aparelho.");
        }
        entregas.remove(e);
        this.situacao = SituacaoAparelho.DISPONIVEL;
    }

    private void exigirUltima(EntregaAparelho e) {
        if (!Objects.equals(entregas.getLast(), e)) {
            throw new RegraNegocioException("O aparelho já foi entregue de novo depois desta entrega.");
        }
    }

    public void mudarSituacao(SituacaoAparelho nova, String motivo) {
        if (situacao == SituacaoAparelho.EM_USO) {
            throw new RegraNegocioException("O aparelho está com " + entregaAberta().orElseThrow().getResponsavel()
                    + ". Registre a devolução ou o extravio.");
        }
        if (nova == null || nova == SituacaoAparelho.EM_USO || nova == situacao) {
            throw new RegraNegocioException("Escolha a nova situação.");
        }
        this.motivoSituacao = Textos.obrigatorio(motivo, 1000, "O motivo");
        this.situacao = nova;
    }

    public EspecieAparelho getEspecie() { return especie; }
    public String getModelo() { return modelo; }
    public String getImei() { return imei; }
    public String getImei2() { return imei2; }
    public String getLinha() { return linha; }
    public String getOperadora() { return operadora; }
    public String getPatrimonio() { return patrimonio; }
    public String getContrato() { return contrato; }
    public String getObservacao() { return observacao; }
    public SituacaoAparelho getSituacao() { return situacao; }
    public String getMotivoSituacao() { return motivoSituacao; }
    public List<EntregaAparelho> getEntregas() { return entregas; }
}
