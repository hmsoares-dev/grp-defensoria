/** Listas do Controle Interno que o Administrador mantém em Tabelas (enum ListaSistema na API). */
export const LISTAS_CONTROLE = [
  { lista: 'TCE_DOCUMENTO_PRESTACAO', rota: 'tce-documentos-prestacao', rotulo: 'Documentos da prestação de contas', icone: 'sym_r_fact_check' },
  { lista: 'TCE_ASSUNTO', rota: 'tce-assuntos', rotulo: 'Assuntos', icone: 'sym_r_category' },
  { lista: 'TCE_TIPO_APONTAMENTO', rota: 'tce-tipos-apontamento', rotulo: 'Tipos de apontamento', icone: 'sym_r_report' },
  { lista: 'TCE_ORIGEM', rota: 'tce-origens', rotulo: 'Origem do apontamento', icone: 'sym_r_description' },
  { lista: 'TCE_TIPO_PEDIDO', rota: 'tce-tipos-pedido', rotulo: 'Tipos de pedido', icone: 'sym_r_mark_email_unread' },
  { lista: 'TCE_ORGAO', rota: 'tce-quem-pede', rotulo: 'Quem faz o pedido', icone: 'sym_r_account_balance' },
  { lista: 'TCE_TIPO_PROCESSO', rota: 'tce-tipos-processo', rotulo: 'Tipos de processo do Tribunal', icone: 'sym_r_folder_open' },
  { lista: 'TCE_RESULTADO', rota: 'tce-resultados', rotulo: 'Resultados do julgamento', icone: 'sym_r_gavel' },
] as const

export type ListaControle = (typeof LISTAS_CONTROLE)[number]['lista']
