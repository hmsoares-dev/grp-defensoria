import { ref } from 'vue'
import { ErroApi, getJson } from '../../api/cliente'
import { formatarData, hojeIso } from '../receita/formato'
import { useValorRegra } from '../tabelas/regras'

/** Preenchimento de formulários pelo CNPJ (cadastro da Receita Federal) e pelo CEP. Só o número sai do GRP. */
export interface EnderecoConsultado {
  cep: string | null
  logradouro: string | null
  numero: string | null
  complemento: string | null
  bairro: string | null
  municipio: string | null
  uf: string | null
}
export interface EmpresaConsultada {
  cnpj: string
  razaoSocial: string | null
  nomeFantasia: string | null
  situacao: string | null
  situacaoDesde: string | null
  ativa: boolean
  email: string | null
  telefone: string | null
  endereco: EnderecoConsultado
}

/** O que a consulta tem a dizer, abaixo do campo. */
export interface AvisoConsulta {
  tipo: 'ok' | 'alerta' | 'falha'
  texto: string
}

type Campo = 'nome' | 'nomeFantasia' | 'email' | 'telefone' | keyof EnderecoConsultado
/** Formulário com alguns desses campos; o que ele não tem é ignorado. */
export type FormularioPreenchivel = Partial<Record<Campo, string | null>>

const TAMANHOS: Partial<Record<Campo, number>> = { numero: 20, complemento: 100, bairro: 100, municipio: 100, telefone: 30, email: 150 }
const soDigitos = (v: string | number | null | undefined) => String(v ?? '').replace(/\D/g, '')
const soAlfanumericos = (v: string | number | null | undefined) => String(v ?? '').toUpperCase().replace(/[^A-Z0-9]/g, '')
const formatarCep = (cep: string) => cep.replace(/^(\d{5})(\d{3})$/, '$1-$2')

export function usePreenchimento(form: FormularioPreenchivel) {
  const cnpjLigado = useValorRegra('CONSULTA_CNPJ', hojeIso())
  const cepLigado = useValorRegra('CONSULTA_CEP', hojeIso())
  const avisoCnpj = ref<AvisoConsulta | null>(null)
  const avisoCep = ref<AvisoConsulta | null>(null)
  const consultandoCnpj = ref(false)
  const consultandoCep = ref(false)

  /** O que a consulta escreveu: uma consulta nova pode trocar; o que a pessoa digitou, não. */
  let doSite: Partial<Record<Campo, string>> = {}
  let ultimoCnpj = ''
  let ultimoCep = ''
  let cepAnterior = ''
  let pedido = 0
  let pedidoCep = 0

  /** Chamar ao abrir o formulário: o que já estava gravado não é consultado de novo. */
  function iniciar(cnpj?: string | null) {
    pedido++
    pedidoCep++
    doSite = {}
    cepAnterior = ''
    ultimoCnpj = soAlfanumericos(cnpj)
    ultimoCep = soDigitos(form.cep)
    avisoCnpj.value = avisoCep.value = null
    consultandoCnpj.value = consultandoCep.value = false
  }

  function escrever(campo: Campo, valor: string | null, sempre = false) {
    if (!(campo in form)) return
    const atual = form[campo]
    if (atual && atual !== doSite[campo] && !(sempre && valor)) return
    if (!valor && !atual) return
    const novo = valor?.slice(0, TAMANHOS[campo] ?? 200) ?? null
    form[campo] = novo
    if (novo) doSite[campo] = novo
    else delete doSite[campo]
  }

  /** @param repetir consulta mesmo que o número não tenha mudado (botão da tela) */
  async function pelaReceita(informado: string | number | null, valido: (cnpj: string) => boolean, repetir = false) {
    const cnpj = soAlfanumericos(informado)
    if (cnpj === ultimoCnpj && !repetir) return
    ultimoCnpj = cnpj
    avisoCnpj.value = null
    const atual = ++pedido
    consultandoCnpj.value = false
    if (cnpjLigado.value !== 'PERMITE' || !valido(cnpj)) return
    consultandoCnpj.value = true
    try {
      const e = await getJson<EmpresaConsultada>(`/consultas/cnpj/${cnpj}`)
      if (atual !== pedido) return
      escrever('nome', e.razaoSocial)
      escrever('nomeFantasia', e.nomeFantasia)
      escrever('email', e.email)
      escrever('telefone', e.telefone)
      // Endereço só inteiro: metade da Receita e metade digitada não é endereço de lugar nenhum
      const campos = Object.keys(e.endereco) as (keyof EnderecoConsultado)[]
      if (campos.every((c) => c === 'uf' || !form[c] || form[c] === doSite[c])) {
        for (const c of campos) escrever(c, c === 'cep' && e.endereco.cep ? formatarCep(e.endereco.cep) : e.endereco[c], c === 'uf')
        ultimoCep = soDigitos(form.cep)
        avisoCep.value = null
      }
      const desde = e.situacaoDesde ? ` desde ${formatarData(e.situacaoDesde)}` : ''
      avisoCnpj.value = e.ativa
        ? { tipo: 'ok', texto: `${e.razaoSocial ?? 'Empresa'}: situação ${e.situacao?.toLowerCase() ?? 'não informada'} na Receita Federal. Confira os dados antes de salvar.` }
        : { tipo: 'alerta', texto: `Atenção: na Receita Federal, ${e.razaoSocial ?? 'esta empresa'} está ${e.situacao?.toLowerCase()}${desde}.` }
    } catch (e) {
      if (atual === pedido) avisoCnpj.value = { tipo: 'falha', texto: e instanceof ErroApi ? e.message : 'Não foi possível consultar o CNPJ agora. Preencha os dados à mão.' }
    } finally {
      if (atual === pedido) consultandoCnpj.value = false
    }
  }

  /** Chamar a cada mudança do CEP. Trocar um CEP completo por outro troca também a rua, o bairro e a cidade. */
  async function peloCep(informado: string | number | null) {
    const cep = soDigitos(informado)
    if (cep === ultimoCep) return
    if (ultimoCep.length === 8) cepAnterior = ultimoCep
    ultimoCep = cep
    avisoCep.value = null
    const atual = ++pedidoCep
    consultandoCep.value = false
    if (cepLigado.value !== 'PERMITE' || cep.length !== 8 || cep === cepAnterior) return
    const troca = cepAnterior !== ''
    consultandoCep.value = true
    try {
      const e = await getJson<EnderecoConsultado>(`/consultas/cep/${cep}`)
      if (atual !== pedidoCep) return
      const antes = form.logradouro
      escrever('logradouro', e.logradouro, troca)
      escrever('bairro', e.bairro, troca)
      escrever('municipio', e.municipio, troca)
      escrever('uf', e.uf, true)
      avisoCep.value = {
        tipo: 'ok',
        texto: troca && antes && antes !== form.logradouro
          ? 'Endereço trocado pelo do novo CEP. Confira o número e o complemento.'
          : e.logradouro ? 'Endereço preenchido pelo CEP. Falta o número.' : 'Este CEP é da cidade toda. Informe a rua e o bairro.',
      }
    } catch (e) {
      if (atual === pedidoCep) avisoCep.value = { tipo: 'falha', texto: e instanceof ErroApi ? e.message : 'Não foi possível consultar o CEP agora. Preencha o endereço à mão.' }
    } finally {
      if (atual === pedidoCep) consultandoCep.value = false
    }
  }

  return { iniciar, pelaReceita, peloCep, avisoCnpj, avisoCep, consultandoCnpj, consultandoCep, cnpjLigado, cepLigado }
}
