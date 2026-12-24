import { Dialog } from 'quasar'
import DialogoEdicaoSimultanea from '../componentes/DialogoEdicaoSimultanea.vue'

/** Aviso da API de que o registro mudou depois que a tela o abriu. */
export interface Conflito {
  mensagem: string
  /** Versão a mandar para gravar por cima do que está no banco agora. */
  versaoAtual: string
  alteradoPor: string | null
  alteradoEm: string | null
}

export type Decisao = 'gravar' | 'ver-atual' | 'voltar'

/** Pergunta à pessoa o que fazer. Fechar o aviso é o mesmo que voltar ao formulário: nada é gravado. */
export function perguntarEdicaoSimultanea(conflito: Conflito): Promise<Decisao> {
  return new Promise((resolver) => {
    Dialog.create({ component: DialogoEdicaoSimultanea, componentProps: { conflito } })
      .onOk((d: Decisao) => resolver(d))
      .onCancel(() => resolver('voltar'))
  })
}

/** Recarrega a página inteira: vale para qualquer tela, com a certeza de mostrar só dados atuais. */
export const recarregar = { pagina: () => window.location.reload() }
