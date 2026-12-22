package br.gov.sp.defensoria.grp.licitacoes.pncp;

import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta;

/** Consulta pública aos dados abertos do Compras.gov.br (catálogo de materiais e serviços), sem login. */
public interface ClienteCompras {

    Resposta consultar(String caminho);
}
