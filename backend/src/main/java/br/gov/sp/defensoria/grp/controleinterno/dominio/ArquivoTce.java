package br.gov.sp.defensoria.grp.controleinterno.dominio;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Documento guardado no processo, no apontamento ou pedido, ou no item da prestação de contas (em um só deles). */
@Entity
@Table(schema = "controle_interno", name = "arquivo")
public class ArquivoTce extends EntidadeAuditavel {

    /** A que registro o arquivo pertence. */
    public enum Dono { PROCESSO, REGISTRO, ITEM }

    @Column(name = "processo_id", updatable = false)
    private Long processoId;

    @Column(name = "registro_id", updatable = false)
    private Long registroId;

    @Column(name = "item_prestacao_id", updatable = false)
    private Long itemId;

    @Column(nullable = false, updatable = false, length = 255)
    private String titulo;

    @Column(name = "nome_arquivo", nullable = false, updatable = false, length = 255)
    private String nomeArquivo;

    @Column(name = "tipo_conteudo", nullable = false, updatable = false, length = 100)
    private String tipoConteudo;

    @Column(nullable = false, updatable = false)
    private long tamanho;

    @Column(nullable = false, updatable = false)
    private byte[] conteudo;

    protected ArquivoTce() {
    }

    public ArquivoTce(Dono dono, Long donoId, String titulo, ArquivoRecebido a) {
        switch (dono) {
            case PROCESSO -> this.processoId = donoId;
            case REGISTRO -> this.registroId = donoId;
            case ITEM -> this.itemId = donoId;
        }
        String t = Textos.opcional(titulo, 255, "O título");
        this.titulo = t == null ? a.nome() : t;
        this.nomeArquivo = a.nome();
        this.tipoConteudo = a.tipoConteudo();
        this.conteudo = a.conteudo();
        this.tamanho = a.conteudo().length;
    }

    public Long getProcessoId() { return processoId; }
    public Long getRegistroId() { return registroId; }
    public Long getItemId() { return itemId; }
    public String getTitulo() { return titulo; }
    public String getNomeArquivo() { return nomeArquivo; }
    public String getTipoConteudo() { return tipoConteudo; }
    public byte[] getConteudo() { return conteudo; }
}
