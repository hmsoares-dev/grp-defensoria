import { nextTick, ref, watch } from 'vue'

/**
 * Formulário que fica aberto na página enquanto o registro por trás dele pode ser relido (troca de aba, volta à
 * janela, gravação em outra parte da tela). Guarda a versão do registro com que o formulário foi preenchido:
 *
 * - se o registro mudou mas os dados deste formulário são os mesmos, só acompanha a versão nova;
 * - se os dados mudaram e a pessoa ainda não digitou nada, mostra os atuais;
 * - se os dados mudaram e há algo digitado, preserva a digitação e a versão antiga: ao gravar, a API avisa que
 *   outra pessoa alterou o registro.
 *
 * Mande "versao" ao gravar e chame "gravado" com a resposta.
 */
export function useRegistroAberto<R>(opcoes: {
  registro: () => R | null | undefined
  /** Versão do registro; null se ele ainda não existe. */
  versao: (r: R) => string | null
  /** Os dados do registro que este formulário altera. */
  dados: (r: R) => unknown
  /** Copia o registro para o formulário. */
  preencher: (r: R) => void
  /** Tudo o que a pessoa pode digitar; serve para saber se há algo não gravado. */
  estado: () => unknown
  /** Só quando a mesma tela troca de registro: o que identifica o registro. */
  chave?: (r: R) => unknown
}) {
  const versao = ref<string | null>(null)
  let chave: unknown
  let dadosLidos: string | null = null
  let estadoLido = ''

  const fotografar = () => (estadoLido = JSON.stringify(opcoes.estado()))
  const alterado = () => JSON.stringify(opcoes.estado()) !== estadoLido

  function preencher(r: R) {
    opcoes.preencher(r)
    versao.value = opcoes.versao(r)
    chave = opcoes.chave?.(r)
    dadosLidos = JSON.stringify(opcoes.dados(r))
    fotografar()
    // Ajustes que o próprio formulário faz depois de preenchido não contam como digitação
    const leitura = dadosLidos
    void nextTick(() => {
      if (leitura === dadosLidos) fotografar()
    })
  }

  watch(
    opcoes.registro,
    (r) => {
      if (!r) return
      if (dadosLidos === null || opcoes.chave?.(r) !== chave) return preencher(r)
      if (JSON.stringify(opcoes.dados(r)) === dadosLidos) versao.value = opcoes.versao(r)
      else if (!alterado()) preencher(r)
    },
    { immediate: true },
  )

  return {
    versao,
    /** Há algo digitado e não gravado. */
    alterado,
    /** Depois de gravar: o formulário passa a mostrar o que ficou no banco. */
    gravado: preencher,
    /** Descarta o que foi digitado e volta ao registro lido. */
    reiniciar() {
      const r = opcoes.registro()
      if (r) preencher(r)
      else dadosLidos = null
    },
  }
}
