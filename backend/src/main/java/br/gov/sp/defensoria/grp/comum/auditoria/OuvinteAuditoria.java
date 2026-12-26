package br.gov.sp.defensoria.grp.comum.auditoria;

import br.gov.sp.defensoria.grp.comum.acesso.Area;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.Hibernate;
import org.hibernate.collection.spi.PersistentCollection;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.event.spi.PreCollectionUpdateEvent;
import org.hibernate.event.spi.PreCollectionUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.stereotype.Component;

/**
 * Registra na trilha de auditoria toda inclusão, alteração e exclusão feita pelo GRP em qualquer
 * módulo, sem que cada módulo precise lembrar de fazer isso: ouve o Hibernate e grava o evento na
 * mesma conexão e transação da operação.
 * <p>
 * Estorno e exclusão lógica são alterações reconhecidas pelos campos: situação que passa a
 * ESTORNADA/ANULADA ou EXCLUIDA, data de estorno/exclusão/desativação preenchida, ou "ativo" que
 * passa a falso. Perfis e usuários são registrados pelo próprio módulo Perfis, que descreve a
 * mudança de acesso de forma mais legível.
 */
@Component
class OuvinteAuditoria implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener,
        PreCollectionUpdateEventListener {

    /** Classes que não entram na trilha automática. */
    private static final Set<String> IGNORADAS = Set.of("PreferenciaTelaInicial", "PreferenciaTema", "Perfil", "Usuario");

    /** Lançamentos que mudam o valor de outro registro, com motivo. */
    private static final Set<String> MOVIMENTOS = Set.of("MovimentoExecucao", "MovimentoReceita");
    private static final Set<String> MOVIMENTOS_DE_ESTORNO = Set.of("ESTORNO", "ANULACAO", "CANCELAMENTO");
    private static final Set<String> DATAS_DE_ESTORNO = Set.of("estornadoEm", "anuladoEm");
    private static final Set<String> DATAS_DE_EXCLUSAO = Set.of("excluidoEm", "desativadoEm");

    private final RegistroAuditoria registro;

    OuvinteAuditoria(RegistroAuditoria registro, EntityManagerFactory emf) {
        this.registro = registro;
        EventListenerRegistry ouvintes = emf.unwrap(SessionFactoryImplementor.class).getEventListenerRegistry();
        ouvintes.appendListeners(EventType.POST_INSERT, this);
        ouvintes.appendListeners(EventType.POST_UPDATE, this);
        ouvintes.appendListeners(EventType.POST_DELETE, this);
        ouvintes.appendListeners(EventType.PRE_COLLECTION_UPDATE, this);
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }

    // ---------- inclusão ----------

    @Override
    public void onPostInsert(PostInsertEvent e) {
        Class<?> classe = Hibernate.getClass(e.getEntity());
        if (ignorar(classe)) {
            return;
        }
        String[] nomes = e.getPersister().getPropertyNames();
        Object[] estado = e.getState();
        List<EventoAuditoria.Alteracao> campos = new ArrayList<>();
        for (int i = 0; i < nomes.length; i++) {
            if (relevante(nomes[i], estado[i]) && estado[i] != null) {
                campos.add(new EventoAuditoria.Alteracao(Descricoes.campo(nomes[i]), null, Descricoes.texto(estado[i])));
            }
        }
        boolean movimento = MOVIMENTOS.contains(classe.getSimpleName());
        TipoEvento tipo = movimento && MOVIMENTOS_DE_ESTORNO.contains(String.valueOf(Descricoes.valor(nomes, estado, "tipo")))
                ? TipoEvento.ESTORNO : TipoEvento.INCLUSAO;
        String motivo = movimento ? (String) Descricoes.valor(nomes, estado, "motivo") : null;
        gravar(e.getSession(), classe, e.getPersister(), e.getId(), tipo, nomes, estado, motivo, campos);
    }

    // ---------- alteração, estorno e exclusão lógica ----------

    @Override
    public void onPostUpdate(PostUpdateEvent e) {
        Class<?> classe = Hibernate.getClass(e.getEntity());
        if (ignorar(classe)) {
            return;
        }
        String[] nomes = e.getPersister().getPropertyNames();
        Object[] novo = e.getState();
        Object[] antigo = e.getOldState();
        TipoEvento tipo = TipoEvento.ALTERACAO;
        String motivo = null;
        List<EventoAuditoria.Alteracao> campos = new ArrayList<>();
        for (int i = 0; i < nomes.length; i++) {
            String nome = nomes[i];
            Object antes = antigo == null ? null : antigo[i];
            Object depois = novo[i];
            if (!relevante(nome, depois) || Descricoes.colecao(antes)) {
                continue;
            }
            String textoAntes = antigo == null ? "?" : Descricoes.texto(antes);
            String textoDepois = Descricoes.texto(depois);
            if (Objects.equals(textoAntes, textoDepois)) {
                continue;
            }
            campos.add(new EventoAuditoria.Alteracao(Descricoes.campo(nome), textoAntes, textoDepois));
            tipo = mais(tipo, tipoDaMudanca(nome, antes, depois));
            if (motivo == null && depois instanceof String s && !s.isBlank()
                    && (nome.startsWith("motivo") || nome.endsWith("Motivo"))) {
                motivo = s;
            }
        }
        if (campos.isEmpty()) {
            return;
        }
        gravar(e.getSession(), classe, e.getPersister(), e.getId(), tipo, nomes, novo, motivo, campos);
    }

    private static TipoEvento tipoDaMudanca(String nome, Object antes, Object depois) {
        if (nome.equals("situacao") && depois != null) {
            String s = depois instanceof Enum<?> en ? en.name() : String.valueOf(depois);
            if (s.startsWith("ESTORN") || s.startsWith("ANULAD")) {
                return TipoEvento.ESTORNO;
            }
            if (s.startsWith("EXCLUID")) {
                return TipoEvento.EXCLUSAO_LOGICA;
            }
        }
        if (DATAS_DE_ESTORNO.contains(nome) && antes == null && depois != null) {
            return TipoEvento.ESTORNO;
        }
        if (DATAS_DE_EXCLUSAO.contains(nome) && antes == null && depois != null) {
            return TipoEvento.EXCLUSAO_LOGICA;
        }
        if (nome.equals("ativo") && Boolean.TRUE.equals(antes) && Boolean.FALSE.equals(depois)) {
            return TipoEvento.EXCLUSAO_LOGICA;
        }
        return TipoEvento.ALTERACAO;
    }

    /** Exclusão lógica vale mais que estorno, que vale mais que uma simples alteração. */
    private static TipoEvento mais(TipoEvento atual, TipoEvento novo) {
        if (atual == TipoEvento.EXCLUSAO_LOGICA || novo == TipoEvento.ALTERACAO) {
            return atual;
        }
        return novo;
    }

    // ---------- exclusão definitiva ----------

    @Override
    public void onPostDelete(PostDeleteEvent e) {
        Class<?> classe = Hibernate.getClass(e.getEntity());
        if (ignorar(classe)) {
            return;
        }
        String[] nomes = e.getPersister().getPropertyNames();
        Object[] estado = e.getDeletedState();
        List<EventoAuditoria.Alteracao> campos = new ArrayList<>();
        if (estado != null) {
            for (int i = 0; i < nomes.length; i++) {
                if (relevante(nomes[i], estado[i]) && estado[i] != null) {
                    campos.add(new EventoAuditoria.Alteracao(Descricoes.campo(nomes[i]), Descricoes.texto(estado[i]), null));
                }
            }
        }
        gravar(e.getSession(), classe, e.getPersister(), e.getId(), TipoEvento.EXCLUSAO, nomes, estado, null, campos);
    }

    // ---------- listas dentro do registro (meses de um empenho, itens...) ----------

    @Override
    public void onPreUpdateCollection(PreCollectionUpdateEvent e) {
        Object dono = e.getAffectedOwnerOrNull();
        if (dono == null) {
            return;
        }
        Class<?> classe = Hibernate.getClass(dono);
        if (ignorar(classe)) {
            return;
        }
        PersistentCollection<?> colecao = e.getCollection();
        String antes = textoDaColecao(colecao, colecao.getStoredSnapshot());
        String depois = textoDaColecao(colecao, colecao);
        if (Objects.equals(antes, depois)) {
            return;
        }
        String papel = colecao.getRole();
        String propriedade = papel.substring(papel.lastIndexOf('.') + 1);
        EntityPersister persister = e.getSession().getEntityPersister(null, dono);
        String[] nomes = persister.getPropertyNames();
        Object[] estado = persister.getValues(dono);
        gravar(e.getSession(), classe, persister, e.getAffectedOwnerIdOrNull(), TipoEvento.ALTERACAO, nomes, estado, null,
                List.of(new EventoAuditoria.Alteracao(Descricoes.campo(propriedade), antes, depois)));
    }

    private static String textoDaColecao(PersistentCollection<?> colecao, Object conteudo) {
        if (conteudo == null) {
            return null;
        }
        Collection<?> elementos;
        if (colecao instanceof Map<?, ?> && conteudo instanceof Map<?, ?> mapa) {
            elementos = mapa.entrySet().stream()
                    .map(en -> Descricoes.texto(en.getKey()) + ": " + Descricoes.texto(en.getValue()))
                    .toList();
            return elementos.stream().map(String::valueOf).sorted().collect(Collectors.joining("; "));
        }
        if (conteudo instanceof Map<?, ?> mapa) {
            elementos = mapa.values();
        } else if (conteudo instanceof Collection<?> c) {
            elementos = c;
        } else {
            return String.valueOf(conteudo);
        }
        return elementos.stream().map(Descricoes::texto).map(String::valueOf).sorted().collect(Collectors.joining("; "));
    }

    // ---------- comum ----------

    private static boolean ignorar(Class<?> classe) {
        return IGNORADAS.contains(classe.getSimpleName());
    }

    private static boolean relevante(String nome, Object valor) {
        return !Descricoes.CAMPOS_DE_CONTROLE.contains(nome) && !Descricoes.colecao(valor);
    }

    private void gravar(SharedSessionContractImplementor sessao, Class<?> classe, EntityPersister persister, Object id,
            TipoEvento tipo, String[] nomes, Object[] estado, String motivo, List<EventoAuditoria.Alteracao> campos) {
        String objeto = Descricoes.objeto(classe);
        Area modulo = Descricoes.modulo(classe, nomes, estado);
        String tabela = tabela(persister);
        EventoAuditoria evento = new EventoAuditoria(Instant.now(), registro.usuarioAtual(), modulo, tipo, objeto, tabela,
                id == null ? null : String.valueOf(id), Descricoes.descricao(objeto, id, nomes, estado), motivo, campos);
        Connection conexao = sessao.getJdbcCoordinator().getLogicalConnection().getPhysicalConnection();
        try {
            registro.gravar(conexao, evento);
        } catch (SQLException ex) {
            throw new IllegalStateException("Não foi possível gravar a trilha de auditoria", ex);
        }
    }

    private static String tabela(EntityPersister persister) {
        if (persister instanceof org.hibernate.persister.entity.AbstractEntityPersister p) {
            return p.getTableName();
        }
        return persister.getEntityName();
    }
}
