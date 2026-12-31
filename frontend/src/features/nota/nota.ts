import { formatarDocumento } from '../../componentes/documento'

/** O que o XML ou o PDF da nota informa (NF-e ou NFS-e). Usado também no portal do fornecedor: não importar nada das telas internas aqui. */
export interface NotaLida {
  modelo: string
  numero: string | null
  emissao: string | null
  valor: number | null
  emitenteDocumento: string | null
  emitenteNome: string | null
  tomadorDocumento: string | null
  tomadorNome: string | null
  chave: string | null
  cancelada: boolean
}

/** O que não foi achado no arquivo e a pessoa precisa digitar: "número e valor". Vazio se achou tudo. */
export function faltaNaNota(n: NotaLida): string {
  const f = [n.numero ? '' : 'número', n.emissao ? '' : 'emissão', n.valor === null ? 'valor' : ''].filter(Boolean)
  return f.length > 1 ? `${f.slice(0, -1).join(', ')} e ${f.at(-1)}` : (f[0] ?? '')
}

export const mesmaEmpresa = (a: string, b: string) => a.length === 14 && b.length === 14 && a.slice(0, 8) === b.slice(0, 8)

/** "000.123" e "123" são o mesmo número de nota; "123-1" (número e série) e "1231" não são. */
export const mesmoNumero = (a: string, b: string) => semZeros(a) === semZeros(b)
const semZeros = (n: string) => n.toUpperCase().replace(/[^A-Z0-9/-]/g, '').replace(/^0+/, '')

/** 1234.5 → "1234,50", como se digita nos formulários. */
export const valorDigitado = (v: number) => v.toFixed(2).replace('.', ',')

/** O que não combina com os fornecedores do contrato ou da despesa. */
export function avisosDaNota(nota: NotaLida, fornecedores?: { documento: string; nome: string }[]): string[] {
  const avisos: string[] = []
  const cnpj = nota.emitenteDocumento
  if (cnpj && fornecedores?.length && !fornecedores.some((f) => f.documento === cnpj)) {
    const matriz = fornecedores.find((f) => mesmaEmpresa(f.documento, cnpj))
    avisos.push(
      matriz
        ? `A nota é de outra filial de ${matriz.nome}: ${formatarDocumento(cnpj)}. O cadastro tem ${formatarDocumento(matriz.documento)}.`
        : `Quem emitiu a nota (${nota.emitenteNome ? `${nota.emitenteNome}, ` : ''}${formatarDocumento(cnpj)}) não é fornecedor daqui.`,
    )
  }
  if (nota.cancelada) avisos.push('O arquivo informa que esta nota foi cancelada ou substituída.')
  return avisos
}
