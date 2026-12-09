import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { getJson } from '../../api/cliente'
import { estiloBotaoPrimario } from '../../components/Campo'
import { DialogoInclusaoClassificacao, type TipoClassificacao } from './DialogoInclusaoClassificacao'

interface Item {
  id: number
  codigo: string
  descricao: string
}

interface Props {
  titulo: string
  caminho: string
  tipo: TipoClassificacao
}

/** Lista pesquisável de uma tabela de classificação (naturezas de receita ou fontes de recurso). */
export function TabelaClassificacao({ titulo, caminho, tipo }: Props) {
  const [filtro, setFiltro] = useState('')
  const [incluindo, setIncluindo] = useState(false)
  const [aviso, setAviso] = useState<string | null>(null)
  const { data, isPending, error } = useQuery({
    queryKey: [caminho],
    queryFn: () => getJson<Item[]>(caminho),
  })

  const termo = filtro.trim().toLowerCase()
  const itens = (data ?? []).filter(
    (i) => !termo || i.codigo.toLowerCase().includes(termo) || i.descricao.toLowerCase().includes(termo),
  )

  return (
    <section className="space-y-4">
      <header className="flex items-end justify-between gap-4">
        <h1 className="text-xl font-semibold text-slate-800">{titulo}</h1>
        <div className="flex items-center gap-3">
          <input
            aria-label="Pesquisar"
            placeholder="Pesquisar por código ou descrição"
            className="w-80 rounded-md border border-slate-300 px-3 py-1.5 text-sm"
            value={filtro}
            onChange={(e) => setFiltro(e.target.value)}
          />
          <button
            type="button"
            className={estiloBotaoPrimario}
            onClick={() => {
              setAviso(null)
              setIncluindo(true)
            }}
          >
            Adicionar
          </button>
        </div>
      </header>

      {aviso && (
        <p role="status" className="rounded-md bg-emerald-50 px-3 py-2 text-sm text-emerald-800">
          {aviso}
        </p>
      )}
      {incluindo && (
        <DialogoInclusaoClassificacao
          tipo={tipo}
          fechar={() => setIncluindo(false)}
          aoSalvar={(codigo) => setAviso(`Código ${codigo} incluído com sucesso.`)}
        />
      )}

      {isPending && <p className="text-sm text-slate-500">Carregando…</p>}
      {error && <p className="text-sm text-red-700">Não foi possível carregar: {error.message}</p>}

      {data && (
        <table className="w-full border-collapse text-sm">
          <thead>
            <tr className="border-b border-slate-300 text-left text-slate-600">
              <th className="py-2 pr-4 font-medium">Código</th>
              <th className="py-2 font-medium">Descrição</th>
            </tr>
          </thead>
          <tbody>
            {itens.map((i) => (
              <tr key={i.id} className="border-b border-slate-100 hover:bg-slate-50">
                <td className="py-1.5 pr-4 font-mono">{i.codigo}</td>
                <td className="py-1.5">{i.descricao}</td>
              </tr>
            ))}
          </tbody>
          <caption className="caption-bottom pt-2 text-left text-xs text-slate-500">
            {itens.length} de {data.length} registros
          </caption>
        </table>
      )}
    </section>
  )
}
