package br.gov.sp.defensoria.grp.imoveis.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis;
import br.gov.sp.defensoria.grp.imoveis.dominio.ContratoImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Documento;
import br.gov.sp.defensoria.grp.imoveis.dominio.Fatura;
import br.gov.sp.defensoria.grp.imoveis.dominio.Gasto;
import br.gov.sp.defensoria.grp.imoveis.dominio.Imovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.ItemApoioImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.ObraImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Servico;
import br.gov.sp.defensoria.grp.imoveis.dominio.TipoApoio;
import br.gov.sp.defensoria.grp.imoveis.dominio.Vistoria;
import br.gov.sp.defensoria.grp.imoveis.infra.ContratoImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.DocumentoImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.FaturaRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.GastoRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.ImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.ObraImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.ServicoRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.VistoriaRepository;
import br.gov.sp.defensoria.grp.obras.ObrasParaImoveis;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro do imóvel e de tudo o que é registrado nele: contratos e obras ligados, vistorias, documentos
 * (AVCB, alvarás), contas de consumo e faturas, e gastos de implantação e adaptação.
 */
@Service
@Transactional
public class ImoveisService {

    public record DadosVinculoContrato(Long contratoId, Long tipoContratoId, BigDecimal percentualRateio,
                                       String observacao) {
    }

    public record DadosVinculoObra(Long obraId, String observacao) {
    }

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final ImovelRepository imoveis;
    private final ContratoImovelRepository contratosImovel;
    private final ObraImovelRepository obrasImovel;
    private final VistoriaRepository vistorias;
    private final DocumentoImovelRepository documentos;
    private final ServicoRepository servicos;
    private final FaturaRepository faturas;
    private final GastoRepository gastos;
    private final ApoioImoveisService apoio;
    private final ContratosParaImoveis contratos;
    private final ObrasParaImoveis obras;
    private final UnidadesDaDefensoria unidades;
    private final EntityManager banco;

    ImoveisService(ImovelRepository imoveis, ContratoImovelRepository contratosImovel, ObraImovelRepository obrasImovel,
                   VistoriaRepository vistorias, DocumentoImovelRepository documentos, ServicoRepository servicos,
                   FaturaRepository faturas, GastoRepository gastos, ApoioImoveisService apoio,
                   ContratosParaImoveis contratos, ObrasParaImoveis obras,
                   UnidadesDaDefensoria unidades, EntityManager banco) {
        this.unidades = unidades;
        this.banco = banco;
        this.imoveis = imoveis;
        this.contratosImovel = contratosImovel;
        this.obrasImovel = obrasImovel;
        this.vistorias = vistorias;
        this.documentos = documentos;
        this.servicos = servicos;
        this.faturas = faturas;
        this.gastos = gastos;
        this.apoio = apoio;
        this.contratos = contratos;
        this.obras = obras;
    }

    // ---------- Imóvel ----------

    @Transactional(readOnly = true)
    public List<Imovel> imoveis() {
        return imoveis.findAllByOrderByNome();
    }

    @Transactional(readOnly = true)
    public Imovel imovel(Long id) {
        return imoveis.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Imóvel não encontrado."));
    }

    public Imovel salvar(Long id, Imovel.Dados d, Map<Long, String> caracteristicas) {
        Imovel i = id == null ? new Imovel() : imovel(id);
        unidades.exigirRegional(d.regionalId(), i.getRegionalId());
        if (d.unidades() != null) {
            unidades.exigirUnidades(d.unidades(), i.getUnidades());
        }
        ItemApoioImovel tipo = apoio.exigir(Textos.exigir(d.tipoImovelId(), "O tipo do imóvel"),
                TipoApoio.TIPO_IMOVEL, i.getTipoImovelId());
        i.alterar(d, tipo.getNatureza());
        imoveis.findByNomeIgnoreCase(i.getNome()).filter(o -> !o.getId().equals(i.getId())).ifPresent(o -> {
            throw new RegraNegocioException("Já existe o imóvel “" + o.getNome() + "”.");
        });
        Map<Long, String> respostas = new HashMap<>();
        if (caracteristicas != null) {
            caracteristicas.forEach((cid, valor) -> {
                ItemApoioImovel c = apoio.exigir(cid, TipoApoio.CARACTERISTICA, i.getCaracteristicas().containsKey(cid) ? cid : null);
                String v = c.getTipoResposta().normalizar(valor, c.getDescricao());
                if (v != null) {
                    respostas.put(cid, v);
                }
            });
        }
        i.definirCaracteristicas(respostas);
        imoveis.saveAndFlush(i);
        // a Regional pode ter mudado junto com as Unidades do imóvel
        banco.refresh(i);
        return i;
    }

    /** Só exclui imóvel sem nada registrado; com histórico, o caminho é desativar. */
    public void excluir(Long id) {
        Imovel i = imovel(id);
        boolean temHistorico = !contratosImovel.findByImovelIdOrderById(id).isEmpty()
                || !obrasImovel.findByImovelIdOrderById(id).isEmpty()
                || !vistorias.findByImovelIdOrderByDataVistoriaDescIdDesc(id).isEmpty()
                || !documentos.findByImovelIdOrderByDataEmissaoDescIdDesc(id).isEmpty()
                || !servicos.findByImovelIdOrderById(id).isEmpty()
                || !gastos.findByImovelIdOrderByDataGastoDescIdDesc(id).isEmpty();
        if (temHistorico) {
            throw new RegraNegocioException("O imóvel “" + i.getNome()
                    + "” já tem contratos, obras, vistorias, documentos, contas ou gastos. Desative-o para manter o histórico.");
        }
        imoveis.delete(i);
    }

    // ---------- Contratos ----------

    @Transactional(readOnly = true)
    public List<ContratoImovel> contratosDo(Long imovelId) {
        return contratosImovel.findByImovelIdOrderById(imovelId);
    }

    public ContratoImovel vincularContrato(Long imovelId, Long vinculoId, DadosVinculoContrato d) {
        imovel(imovelId);
        ContratoImovel v;
        if (vinculoId == null) {
            if (d.contratoId() == null || contratos.contratos(List.of(d.contratoId())).isEmpty()) {
                throw new RegraNegocioException("Escolha o contrato.");
            }
            contratosImovel.findByImovelIdAndContratoId(imovelId, d.contratoId()).ifPresent(o -> {
                throw new RegraNegocioException("Este contrato já está ligado ao imóvel.");
            });
            if (contratoDeObraDoImovel(imovelId, d.contratoId())) {
                throw new RegraNegocioException("Este é o contrato de uma obra já ligada ao imóvel (aba Obras); "
                        + "os pagamentos dele já entram no custo da Unidade.");
            }
            v = new ContratoImovel(imovelId, d.contratoId());
        } else {
            v = contratoDoImovel(imovelId, vinculoId);
        }
        apoio.exigir(Textos.exigir(d.tipoContratoId(), "O tipo de contrato"), TipoApoio.TIPO_CONTRATO, v.getTipoContratoId());
        v.alterar(d.tipoContratoId(), d.percentualRateio(), d.observacao());
        BigDecimal outros = contratosImovel.findByContratoId(v.getContratoId()).stream()
                .filter(o -> !o.getId().equals(v.getId())).map(ContratoImovel::getPercentualRateio)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (outros.add(v.getPercentualRateio()).compareTo(CEM) > 0) {
            NumberFormat f = NumberFormat.getNumberInstance(Locale.of("pt", "BR"));
            throw new RegraNegocioException("Este contrato já tem " + f.format(outros)
                    + "% em outros imóveis; a soma das partes não pode passar de 100%.");
        }
        return contratosImovel.save(v);
    }

    public void desvincularContrato(Long imovelId, Long vinculoId) {
        contratosImovel.delete(contratoDoImovel(imovelId, vinculoId));
    }

    private ContratoImovel contratoDoImovel(Long imovelId, Long vinculoId) {
        return contratosImovel.findById(vinculoId).filter(v -> v.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contrato do imóvel não encontrado."));
    }

    // ---------- Obras ----------

    @Transactional(readOnly = true)
    public List<ObraImovel> obrasDo(Long imovelId) {
        return obrasImovel.findByImovelIdOrderById(imovelId);
    }

    public ObraImovel vincularObra(Long imovelId, DadosVinculoObra d) {
        imovel(imovelId);
        if (d.obraId() == null || obras.obras(List.of(d.obraId())).isEmpty()) {
            throw new RegraNegocioException("Escolha a obra.");
        }
        obrasImovel.findByObraId(d.obraId()).ifPresent(o -> {
            throw new RegraNegocioException(o.getImovelId().equals(imovelId) ? "Esta obra já está ligada ao imóvel."
                    : "Esta obra já está ligada ao imóvel “" + imovel(o.getImovelId()).getNome() + "”.");
        });
        Long contratoDaObra = obras.obras(List.of(d.obraId())).getFirst().contratoId();
        if (contratosImovel.findByImovelIdAndContratoId(imovelId, contratoDaObra).isPresent()) {
            throw new RegraNegocioException("O contrato desta obra já está ligado ao imóvel na aba Contratos. "
                    + "Tire-o de lá antes de ligar a obra, para o custo não ser contado duas vezes.");
        }
        return obrasImovel.save(new ObraImovel(imovelId, d.obraId(), d.observacao()));
    }

    public void desvincularObra(Long imovelId, Long vinculoId) {
        ObraImovel v = obrasImovel.findById(vinculoId).filter(o -> o.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Obra do imóvel não encontrada."));
        obrasImovel.delete(v);
    }

    // ---------- Vistorias ----------

    @Transactional(readOnly = true)
    public List<Vistoria> vistoriasDo(Long imovelId) {
        return vistorias.findByImovelIdOrderByDataVistoriaDescIdDesc(imovelId);
    }

    public Vistoria salvarVistoria(Long imovelId, Long id, Vistoria.Dados d) {
        imovel(imovelId);
        Vistoria v = id == null ? new Vistoria(imovelId) : vistorias.findById(id)
                .filter(x -> x.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vistoria não encontrada."));
        v.alterar(d, LocalDate.now());
        return vistorias.save(v);
    }

    public void excluirVistoria(Long imovelId, Long id) {
        vistorias.delete(vistorias.findById(id).filter(x -> x.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Vistoria não encontrada.")));
    }

    // ---------- Documentos (AVCB, alvarás) ----------

    @Transactional(readOnly = true)
    public List<Documento> documentosDo(Long imovelId) {
        return documentos.findByImovelIdOrderByDataEmissaoDescIdDesc(imovelId);
    }

    public Documento salvarDocumento(Long imovelId, Long id, Documento.Dados d) {
        imovel(imovelId);
        Documento doc = id == null ? new Documento(imovelId) : documentos.findById(id)
                .filter(x -> x.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
        apoio.exigir(Textos.exigir(d.tipoDocumentoId(), "O tipo de documento"), TipoApoio.TIPO_DOCUMENTO,
                doc.getTipoDocumentoId());
        doc.alterar(d, LocalDate.now());
        return documentos.save(doc);
    }

    public void excluirDocumento(Long imovelId, Long id) {
        documentos.delete(documentos.findById(id).filter(x -> x.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado.")));
    }

    // ---------- Contas de consumo e faturas ----------

    @Transactional(readOnly = true)
    public List<Servico> servicosDo(Long imovelId) {
        return servicos.findByImovelIdOrderById(imovelId);
    }

    @Transactional(readOnly = true)
    public List<Fatura> faturasDe(List<Long> servicoIds) {
        return servicoIds.isEmpty() ? List.of() : faturas.findByServicoIdInOrderByAnoDescMesDesc(servicoIds);
    }

    public Servico salvarServico(Long imovelId, Long id, Servico.Dados d) {
        imovel(imovelId);
        Servico s = id == null ? new Servico(imovelId) : servicoDoImovel(imovelId, id);
        apoio.exigir(Textos.exigir(d.tipoServicoId(), "O tipo de conta"), TipoApoio.TIPO_SERVICO, s.getTipoServicoId());
        if (d.contratoId() != null && contratos.contratos(List.of(d.contratoId())).isEmpty()) {
            throw new RegraNegocioException("Contrato não encontrado.");
        }
        s.alterar(d);
        return servicos.save(s);
    }

    public void excluirServico(Long imovelId, Long id) {
        Servico s = servicoDoImovel(imovelId, id);
        if (faturas.existsByServicoId(id)) {
            throw new RegraNegocioException("Esta conta já tem faturas. Desative-a para manter o histórico.");
        }
        servicos.delete(s);
    }

    public Fatura salvarFatura(Long imovelId, Long servicoId, Long id, Fatura.Dados d) {
        servicoDoImovel(imovelId, servicoId);
        Fatura f = id == null ? new Fatura(servicoId) : faturaDoServico(servicoId, id);
        f.alterar(d, LocalDate.now());
        faturas.findByServicoIdAndAnoAndMes(servicoId, (short) f.getAno(), (short) f.getMes())
                .filter(o -> !o.getId().equals(f.getId())).ifPresent(o -> {
                    throw new RegraNegocioException("Já há fatura desta conta em " + String.format("%02d/%d", o.getMes(), o.getAno())
                            + ". Altere a que já existe.");
                });
        return faturas.save(f);
    }

    public void excluirFatura(Long imovelId, Long servicoId, Long id) {
        servicoDoImovel(imovelId, servicoId);
        faturas.delete(faturaDoServico(servicoId, id));
    }

    private Servico servicoDoImovel(Long imovelId, Long id) {
        return servicos.findById(id).filter(x -> x.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
    }

    private Fatura faturaDoServico(Long servicoId, Long id) {
        return faturas.findById(id).filter(x -> x.getServicoId().equals(servicoId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fatura não encontrada."));
    }

    // ---------- Gastos de implantação e adaptação ----------

    @Transactional(readOnly = true)
    public List<Gasto> gastosDo(Long imovelId) {
        return gastos.findByImovelIdOrderByDataGastoDescIdDesc(imovelId);
    }

    public Gasto salvarGasto(Long imovelId, Long id, Gasto.Dados d) {
        imovel(imovelId);
        Gasto g = id == null ? new Gasto(imovelId) : gastos.findById(id).filter(x -> x.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Gasto não encontrado."));
        apoio.exigir(Textos.exigir(d.categoriaId(), "A categoria"), TipoApoio.CATEGORIA_GASTO, g.getCategoriaId());
        if (d.contratoId() != null) {
            if (contratos.contratos(List.of(d.contratoId())).isEmpty()) {
                throw new RegraNegocioException("Contrato não encontrado.");
            }
            // os pagamentos de contrato ligado ao imóvel (ou de obra dele) já entram no custo: não contar duas vezes
            boolean ligado = contratosImovel.findByImovelIdAndContratoId(imovelId, d.contratoId()).isPresent()
                    || contratoDeObraDoImovel(imovelId, d.contratoId());
            if (ligado) {
                throw new RegraNegocioException("Este contrato já está ligado ao imóvel (aba Contratos ou Obras) e "
                        + "os pagamentos dele já entram no custo da Unidade. Não lance o mesmo valor como gasto.");
            }
        }
        g.alterar(d, LocalDate.now());
        return gastos.save(g);
    }

    private boolean contratoDeObraDoImovel(Long imovelId, Long contratoId) {
        List<Long> ids = obrasImovel.findByImovelIdOrderById(imovelId).stream().map(ObraImovel::getObraId).toList();
        return obras.obras(ids).stream().anyMatch(o -> o.contratoId().equals(contratoId));
    }

    public void excluirGasto(Long imovelId, Long id) {
        gastos.delete(gastos.findById(id).filter(x -> x.getImovelId().equals(imovelId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Gasto não encontrado.")));
    }

    /** Exigência de valor informado (mensagem no padrão do GRP). */
    private static final class Textos {
        static <T> T exigir(T v, String campo) {
            if (v == null) {
                throw new RegraNegocioException("Informe " + campo.toLowerCase() + ".");
            }
            return v;
        }
    }
}
