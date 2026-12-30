package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Um termo enviado para alguém assinar no GRP. Guarda a cópia do texto que a pessoa leu, quem respondeu, quando e de que
 * computador. Depois de respondido, nada muda.
 */
@Entity
@Table(schema = "equipamentos", name = "envio_termo")
public class EnvioTermo extends EntidadeAuditavel {

    public enum Termo {
        RECEBIMENTO("Termo de recebimento"), DEVOLUCAO("Termo de devolução");

        private final String nome;

        Termo(String nome) {
            this.nome = nome;
        }

        public String nome() {
            return nome;
        }
    }

    public enum Situacao { AGUARDANDO, ASSINADO, RECUSADO, CANCELADO }

    private static final DateTimeFormatter MOMENTO =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm").withZone(ZoneId.of("America/Sao_Paulo"));

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entrega_id", nullable = false, updatable = false)
    private EntregaAparelho entrega;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private Termo termo;

    @Column(nullable = false, updatable = false)
    private String texto;

    /** Usuário de rede de quem assina, em minúsculas. */
    @Column(nullable = false, updatable = false, length = 100)
    private String login;

    @Column(nullable = false, updatable = false, length = 150)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Situacao situacao = Situacao.AGUARDANDO;

    @Column(name = "respondido_em")
    private Instant respondidoEm;

    @Column(name = "respondido_por", length = 100)
    private String respondidoPor;

    @Column(name = "endereco_ip", length = 45)
    private String enderecoIp;

    /** Falso quando o GRP estava sem login: a assinatura fica registrada, mas não comprova quem assinou. */
    @Column(name = "identidade_confirmada")
    private Boolean identidadeConfirmada;

    @Column(length = 64)
    private String codigo;

    @Column(length = 500)
    private String motivo;

    /** Quem está respondendo.
     *  @param comLogin se a pessoa entrou no GRP com usuário e senha */
    public record Quem(String login, String ip, boolean comLogin) {
    }

    protected EnvioTermo() {
    }

    EnvioTermo(EntregaAparelho entrega, Termo termo, String texto, String login, String nome) {
        this.entrega = entrega;
        this.termo = termo;
        this.texto = texto;
        this.login = normalizarLogin(login);
        this.nome = Textos.obrigatorio(nome, 150, "O nome de quem vai assinar");
    }

    public static String normalizarLogin(String digitado) {
        String l = Textos.obrigatorio(digitado, 100, "O usuário de rede de quem vai assinar").toLowerCase(Locale.ROOT);
        if (!l.matches("[a-z0-9][a-z0-9._@-]*")) {
            throw new RegraNegocioException("O usuário de rede não tem espaço nem acento. Exemplo: ana.lima.");
        }
        return l;
    }

    public void assinar(Quem quem) {
        responder(quem, Situacao.ASSINADO);
        this.identidadeConfirmada = quem.comLogin();
        this.codigo = calcularCodigo();
    }

    public void recusar(Quem quem, String motivo) {
        this.motivo = Textos.obrigatorio(motivo, 500, "O motivo");
        responder(quem, Situacao.RECUSADO);
        this.identidadeConfirmada = quem.comLogin();
    }

    void cancelar(String quem, String motivo) {
        this.motivo = Textos.obrigatorio(motivo, 500, "O motivo");
        responder(new Quem(quem, null, true), Situacao.CANCELADO);
    }

    void encerrarRecusa() {
        if (situacao == Situacao.RECUSADO) {
            this.situacao = Situacao.CANCELADO;
        }
    }

    private void responder(Quem quem, Situacao nova) {
        if (situacao != Situacao.AGUARDANDO) {
            throw new RegraNegocioException(switch (situacao) {
                case ASSINADO -> "Este termo já foi assinado.";
                case RECUSADO -> "Este termo já foi recusado.";
                default -> "O envio deste termo foi cancelado pela área que cuida dos equipamentos.";
            });
        }
        this.situacao = nova;
        this.respondidoEm = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        this.respondidoPor = quem.login();
        this.enderecoIp = quem.ip();
    }

    /** O mesmo registro dá sempre o mesmo código: se alguém mexer no banco, ele deixa de bater. */
    private String calcularCodigo() {
        String tudo = String.join("\n", texto, login, nome, respondidoPor, respondidoEm.toString(), String.valueOf(identidadeConfirmada));
        try {
            return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(tudo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean codigoConfere() {
        return codigo != null && codigo.equals(calcularCodigo());
    }

    /** O que vai no fim do termo assinado. */
    public String textoDaAssinatura() {
        return "Assinado eletronicamente no GRP por " + nome + " (" + login + "), em " + MOMENTO.format(respondidoEm) + ".\n"
                + "Código de conferência: " + codigo.substring(0, 16).replaceAll("(.{4})(?!$)", "$1-")
                + (identidadeConfirmada ? "" : "\nAssinatura feita sem login no GRP: não comprova quem assinou.");
    }

    public EntregaAparelho getEntrega() { return entrega; }
    public Termo getTermo() { return termo; }
    public String getTexto() { return texto; }
    public String getLogin() { return login; }
    public String getNome() { return nome; }
    public Situacao getSituacao() { return situacao; }
    public Instant getRespondidoEm() { return respondidoEm; }
    public String getRespondidoPor() { return respondidoPor; }
    public Boolean getIdentidadeConfirmada() { return identidadeConfirmada; }
    public String getCodigo() { return codigo; }
    public String getMotivo() { return motivo; }
}
