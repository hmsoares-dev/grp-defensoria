package br.gov.sp.defensoria.grp.comum;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Base de todas as entidades do GRP: identificador, trilha de quem criou e alterou, e controle de concorrência.
 */
@MappedSuperclass
@EntityListeners({AuditingEntityListener.class, EdicaoSimultanea.class})
public abstract class EntidadeAuditavel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreatedDate
    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @CreatedBy
    @Column(name = "criado_por", nullable = false, updatable = false)
    private String criadoPor;

    @LastModifiedDate
    @Column(name = "alterado_em")
    private Instant alteradoEm;

    @LastModifiedBy
    @Column(name = "alterado_por")
    private String alteradoPor;

    @Version
    @Column(nullable = false)
    private long versao;

    public Long getId() {
        return id;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public String getCriadoPor() {
        return criadoPor;
    }

    public Instant getAlteradoEm() {
        return alteradoEm;
    }

    public String getAlteradoPor() {
        return alteradoPor;
    }

    public long getVersao() {
        return versao;
    }

    /** Faz o registro contar como alterado mesmo que só as listas dele tenham mudado. */
    void marcarAlteracao() {
        this.alteradoEm = Instant.now();
    }
}
