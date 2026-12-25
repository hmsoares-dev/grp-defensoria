import { Dialog } from 'quasar'
import DialogoLiberacao from '../componentes/DialogoLiberacao.vue'

/** Regra que o Administrador Geral pode deixar passar, com a consequência explicada pela API. */
export interface PedidoLiberacao {
  /** Nome da regra (ex.: "Pagamento sem ateste"). */
  regra: string
  /** O que acontece se a pessoa liberar. */
  mensagem: string
  /** Justificativa já escrita para outra regra da mesma gravação. */
  justificativa: string
  /** Menor tamanho aceito, definido em Tabelas, Regras do sistema. */
  minimo: number
}

export const JUSTIFICATIVA_MAXIMA = 500

/** Pede a justificativa do Administrador Geral. Devolve null se a pessoa desistir: nada é gravado. */
export function pedirLiberacao(pedido: PedidoLiberacao): Promise<string | null> {
  return new Promise((resolver) => {
    Dialog.create({ component: DialogoLiberacao, componentProps: { pedido } })
      .onOk((justificativa: string) => resolver(justificativa))
      .onCancel(() => resolver(null))
  })
}
