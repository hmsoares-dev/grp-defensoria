/** Listas de Licenças e equipamentos que o Administrador mantém em Tabelas (enum ListaSistema na API). */
export const LISTAS_EQUIPAMENTOS = [
  { lista: 'EQUIPAMENTO_OPERADORA', rota: 'equipamentos-operadoras', rotulo: 'Operadoras', icone: 'sym_r_cell_tower' },
  { lista: 'EQUIPAMENTO_ACESSORIO', rota: 'equipamentos-acessorios', rotulo: 'Acessórios', icone: 'sym_r_cable' },
  { lista: 'EQUIPAMENTO_ESTADO', rota: 'equipamentos-estados', rotulo: 'Estado do equipamento', icone: 'sym_r_build_circle' },
  { lista: 'LICENCA_TIPO', rota: 'licencas-tipos', rotulo: 'Tipos de licença', icone: 'sym_r_category' },
] as const

export type ListaEquipamentos = (typeof LISTAS_EQUIPAMENTOS)[number]['lista']
