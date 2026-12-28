package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.text.Collator;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta e muda as listas do GRP que têm início e fim em cada item. */
@Service
@Transactional
public class ListasDoSistema {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int TAMANHO_CODIGO = 30;

    private final ItemListaRepository itens;

    ListasDoSistema(ItemListaRepository itens) {
        this.itens = itens;
    }

    /** Todos os períodos da lista, do código menor para o maior e, em cada código, do mais novo para o mais antigo. */
    @Transactional(readOnly = true)
    public List<ItemLista> periodos(ListaSistema lista) {
        return itens.findAllByListaOrderByInicioDesc(lista).stream().sorted(ordem(lista)).toList();
    }

    static Comparator<ItemLista> ordem(ListaSistema lista) {
        return lista.numerica() ? Comparator.comparingInt(i -> Integer.parseInt(i.getCodigo()))
                : Comparator.comparing(ItemLista::getCodigo);
    }

    /** Código e nome dos itens em uso na data, em ordem alfabética. */
    @Transactional(readOnly = true)
    public Map<String, String> emUso(ListaSistema lista, LocalDate data) {
        Collator alfabetica = Collator.getInstance(Locale.of("pt", "BR"));
        Map<String, String> emUso = new LinkedHashMap<>();
        itens.findAllByListaOrderByInicioDesc(lista).stream().filter(i -> i.valeEm(data))
                .sorted(Comparator.comparing(ItemLista::getDescricao, alfabetica))
                .forEach(i -> emUso.put(i.getCodigo(), i.getDescricao()));
        return emUso;
    }

    /** Último nome de cada código, também dos que já saíram da lista. */
    @Transactional(readOnly = true)
    public Map<String, String> nomes(ListaSistema lista) {
        Map<String, String> nomes = new HashMap<>();
        LocalDate hoje = LocalDate.now();
        itens.findAllByListaOrderByInicioDesc(lista).stream().filter(i -> !i.getInicio().isAfter(hoje))
                .forEach(i -> nomes.putIfAbsent(i.getCodigo(), i.getDescricao()));
        return nomes;
    }

    /**
     * O item que a pessoa escolheu precisa estar em uso hoje ou na data do fato: quem lança hoje um documento antigo
     * pode usar o que valia na data dele. O que já estava gravado (anterior) continua valendo.
     *
     * @return o nome do item, para quem o guarda no próprio registro
     */
    @Transactional(readOnly = true)
    public String exigir(ListaSistema lista, Object codigo, Object anterior, LocalDate fato, String recusa) {
        String c = String.valueOf(codigo);
        LocalDate hoje = LocalDate.now();
        List<ItemLista> doCodigo = codigo == null ? List.of() : doCodigo(lista, c);
        return doCodigo.stream().filter(i -> fato != null && i.valeEm(fato)).findFirst()
                .or(() -> doCodigo.stream().filter(i -> i.valeEm(hoje)).findFirst())
                .or(() -> doCodigo.stream().filter(i -> anterior != null && c.equals(String.valueOf(anterior))).findFirst())
                .map(ItemLista::getDescricao)
                .orElseThrow(() -> new RegraNegocioException(recusa));
    }

    ItemLista incluir(ListaSistema lista, String codigo, String descricao, LocalDate inicio, String motivo) {
        exigirNaoPassado(inicio);
        String nome = descricao.trim();
        exigirNomeLivre(lista, null, nome, inicio);
        String c = lista.numerica() ? codigoDoTce(lista, codigo) : codigoDoNome(lista, nome);
        if (!doCodigo(lista, c).isEmpty()) {
            throw new RegraNegocioException("O código " + c + " já existe nesta lista. Mude o nome dele ou volte a usá-lo.");
        }
        return itens.save(new ItemLista(lista, c, nome, inicio, motivo));
    }

    /** Muda o nome ou volta a usar o item a partir de "inicio"; o período anterior fica no histórico. */
    ItemLista mudar(ListaSistema lista, String codigo, String descricao, LocalDate inicio, String motivo) {
        exigirNaoPassado(inicio);
        ItemLista ultimo = ultimoSemMudancaMarcada(lista, codigo);
        String nome = descricao.trim();
        exigirNomeLivre(lista, codigo, nome, inicio);
        LocalDate depoisDe = ultimo.getFim() == null ? ultimo.getInicio() : ultimo.getFim();
        if (!inicio.isAfter(depoisDe)) {
            throw new RegraNegocioException("Escolha uma data depois de " + depoisDe.format(DATA) + ".");
        }
        if (ultimo.getFim() == null) {
            if (ultimo.getDescricao().equals(nome)) {
                throw new RegraNegocioException("O item já está em uso com esse nome.");
            }
            ultimo.encerrar(inicio.minusDays(1), null);
            // grava o fim antes da nova linha: o banco só aceita um período em aberto por item
            itens.saveAndFlush(ultimo);
        }
        return itens.save(new ItemLista(lista, codigo, nome, inicio, motivo));
    }

    /** Deixa de aparecer para escolha em "aPartirDe". O que já foi gravado com ele não muda. */
    ItemLista encerrar(ListaSistema lista, String codigo, LocalDate aPartirDe, String motivo) {
        exigirNaoPassado(aPartirDe);
        ItemLista ultimo = ultimoSemMudancaMarcada(lista, codigo);
        if (ultimo.getFim() != null) {
            throw new RegraNegocioException("Este item já saiu da lista.");
        }
        if (!aPartirDe.isAfter(ultimo.getInicio())) {
            throw new RegraNegocioException("Escolha uma data depois de " + ultimo.getInicio().format(DATA) + ".");
        }
        if (itens.findAllByListaOrderByInicioDesc(lista).stream()
                .noneMatch(i -> !i.getCodigo().equals(codigo) && i.getFim() == null && i.valeEm(aPartirDe))) {
            throw new RegraNegocioException("A lista precisa de ao menos um item em uso. Inclua outro antes de encerrar este.");
        }
        ultimo.encerrar(aPartirDe.minusDays(1), motivo.trim());
        return ultimo;
    }

    /** Desiste de uma mudança que ainda não começou. O que já valeu nunca sai do histórico. */
    void cancelar(ListaSistema lista, String codigo) {
        List<ItemLista> periodos = doCodigo(lista, codigo);
        ItemLista ultimo = periodos.stream().findFirst().orElseThrow(ListasDoSistema::naoEncontrado);
        LocalDate hoje = LocalDate.now();
        if (ultimo.getInicio().isAfter(hoje)) {
            itens.delete(ultimo);
            itens.flush();
            // o que terminou só para dar lugar a este volta a valer sem fim
            periodos.stream().skip(1).findFirst().filter(i -> i.getMotivoFim() == null).ifPresent(ItemLista::reabrir);
        } else if (ultimo.getFim() != null && !ultimo.getFim().isBefore(hoje)) {
            ultimo.reabrir();
        } else {
            throw new RegraNegocioException("Não há mudança marcada para este item.");
        }
    }

    private List<ItemLista> doCodigo(ListaSistema lista, String codigo) {
        return itens.findAllByListaOrderByInicioDesc(lista).stream().filter(i -> i.getCodigo().equals(codigo)).toList();
    }

    private ItemLista ultimoSemMudancaMarcada(ListaSistema lista, String codigo) {
        ItemLista ultimo = doCodigo(lista, codigo).stream().findFirst().orElseThrow(ListasDoSistema::naoEncontrado);
        LocalDate hoje = LocalDate.now();
        if (ultimo.getInicio().isAfter(hoje) || ultimo.getFim() != null && !ultimo.getFim().isBefore(hoje)) {
            throw new RegraNegocioException("Este item já tem uma mudança marcada. Cancele essa mudança antes de marcar outra.");
        }
        return ultimo;
    }

    private void exigirNomeLivre(ListaSistema lista, String codigo, String nome, LocalDate inicio) {
        if (itens.findAllByListaOrderByInicioDesc(lista).stream().anyMatch(i -> !Objects.equals(i.getCodigo(), codigo)
                && i.getDescricao().equalsIgnoreCase(nome) && (i.getFim() == null || !i.getFim().isBefore(inicio)))) {
            throw new RegraNegocioException("Já existe um item com esse nome nesta lista.");
        }
    }

    private static String codigoDoTce(ListaSistema lista, String codigo) {
        String c = codigo == null ? "" : codigo.trim();
        if (!c.matches("\\d{1,4}") || !lista.aceita(Integer.parseInt(c))) {
            throw new RegraNegocioException(lista == ListaSistema.AUDESP_SITUACAO_OBRA
                    ? "Informe um código de 10 a 49 ou de 90 a 99, como na lista do TCE-SP."
                    : "Informe o código da lista do TCE-SP: um número de 1 a 9999.");
        }
        return String.valueOf(Integer.parseInt(c));
    }

    /** "Nota de débito" vira NOTA_DE_DEBITO. */
    private String codigoDoNome(ListaSistema lista, String nome) {
        String base = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
        String curto = base.isEmpty() ? "ITEM" : base.substring(0, Math.min(base.length(), TAMANHO_CODIGO - 4));
        String c = curto;
        for (int n = 2; !doCodigo(lista, c).isEmpty(); n++) {
            c = curto + "_" + n;
        }
        return c;
    }

    private static void exigirNaoPassado(LocalDate data) {
        if (data.isBefore(LocalDate.now())) {
            throw new RegraNegocioException("A mudança só pode valer a partir de hoje: o que já foi lançado não muda.");
        }
    }

    private static RecursoNaoEncontradoException naoEncontrado() {
        return new RecursoNaoEncontradoException("Item não encontrado nesta lista.");
    }
}
