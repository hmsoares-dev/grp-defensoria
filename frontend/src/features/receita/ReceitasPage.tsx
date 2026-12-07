import { Link } from '@tanstack/react-router'
import { useState } from 'react'
import { ErroApi } from '../../api/cliente'
import { estiloBotaoPrimario, estiloBotaoSecundario, estiloControle } from '../../components/Campo'
import {
  type Arrecadacao,
  type Filtro,
  SITUACOES,
  TIPOS_DOCUMENTO,
  useEstornarArrecadacao,
  useFontes,
  useNaturezas,
  usePesquisaArrecadacoes,
  useUnidadesGestoras,
} from './arrecadacao'
import { formatarData, formatarMoeda, MESES } from './formato'

function primeiroDiaDoMes() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-01`
}

const filtroInicial: Filtro = { inicio: primeiroDiaDoMes(), pagina: 0 }

export function ReceitasPage({ salvo }: { salvo?: boolean }) {
  const [rascunho, setRascunho] = useState<Filtro>(filtroInicial)
  const [filtro, setFiltro] = useState<Filtro>(filtroInicial)
  const [estornando, setEstornando] = useState<Arrecadacao | null>(null)

  const unidades = useUnidadesGestoras()
  const naturezas = useNaturezas()
  const fontes = useFontes()
  const pesquisa = usePesquisaArrecadacoes(filtro)

  const alterar = (campo: keyof Filtro) => (e: { target: { value: string } }) =>
    setRascunho((f) => ({ ...f, [campo]: e.target.value }))

  const pagina = pesquisa.data
  const ultimaPagina = pagina ? Math.max(0, Math.ceil(pagina.total / pagina.tamanho) - 1) : 0

  return (
    <section className="space-y-5">
      <header className="flex items-end justify-between">
        <div>
          <p className="text-xs uppercase tracking-wide text-slate-500">Execução</p>
          <h1 className="text-xl font-semibold text-slate-800">Receitas arrecadadas</h1>
        </div>
        <Link to="/receitas/nova" className={estiloBotaoPrimario}>
          + Nova receita
        </Link>
      </header>

      {salvo && (
        <p role="status" className="rounded-md bg-emerald-50 px-4 py-2 text-sm text-emerald-800">
          Receita salva.
        </p>
      )}

      <form
        className="grid grid-cols-6 items-end gap-3 rounded-md border border-slate-200 bg-slate-50 p-4"
        onSubmit={(e) => {
          e.preventDefault()
          setFiltro({ ...rascunho, pagina: 0 })
        }}
      >
        <label className="col-span-2 text-sm">
          <span className="mb-1 block font-medium text-slate-700">Unidade Gestora</span>
          <select className={estiloControle} value={rascunho.unidadeGestoraId ?? ''} onChange={alterar('unidadeGestoraId')}>
            <option value="">Todas</option>
            {unidades.data?.map((u) => (
              <option key={u.id} value={u.id}>{u.codigo} - {u.nome}</option>
            ))}
          </select>
        </label>
        <label className="text-sm">
          <span className="mb-1 block font-medium text-slate-700">Crédito de</span>
          <input type="date" className={estiloControle} value={rascunho.inicio ?? ''} onChange={alterar('inicio')} />
        </label>
        <label className="text-sm">
          <span className="mb-1 block font-medium text-slate-700">até</span>
          <input type="date" className={estiloControle} value={rascunho.fim ?? ''} onChange={alterar('fim')} />
        </label>
        <label className="col-span-2 text-sm">
          <span className="mb-1 block font-medium text-slate-700">Situação</span>
          <select className={estiloControle} value={rascunho.situacao ?? ''} onChange={alterar('situacao')}>
            <option value="">Todas</option>
            {Object.entries(SITUACOES).map(([v, r]) => (
              <option key={v} value={v}>{r}</option>
            ))}
          </select>
        </label>
        <label className="col-span-2 text-sm">
          <span className="mb-1 block font-medium text-slate-700">Natureza de receita</span>
          <select className={estiloControle} value={rascunho.naturezaId ?? ''} onChange={alterar('naturezaId')}>
            <option value="">Todas</option>
            {naturezas.data?.map((n) => (
              <option key={n.id} value={n.id}>{n.codigo} - {n.descricao}</option>
            ))}
          </select>
        </label>
        <label className="col-span-2 text-sm">
          <span className="mb-1 block font-medium text-slate-700">Fonte de recurso</span>
          <select className={estiloControle} value={rascunho.fonteId ?? ''} onChange={alterar('fonteId')}>
            <option value="">Todas</option>
            {fontes.data?.map((f) => (
              <option key={f.id} value={f.id}>{f.codigo} - {f.descricao}</option>
            ))}
          </select>
        </label>
        <div className="col-span-2 flex justify-end gap-2">
          <button type="submit" className={estiloBotaoPrimario}>Pesquisar</button>
          <button
            type="button"
            className={estiloBotaoSecundario}
            onClick={() => {
              setRascunho(filtroInicial)
              setFiltro(filtroInicial)
            }}
          >
            Limpar
          </button>
        </div>
      </form>

      {pesquisa.isPending && <p className="text-sm text-slate-500">Carregando…</p>}
      {pesquisa.error && <p className="text-sm text-red-700">Não foi possível pesquisar: {pesquisa.error.message}</p>}

      {pagina && (
        <>
          <div className="flex items-baseline justify-between text-sm">
            <p className="text-slate-600">{pagina.total} receita(s) encontrada(s)</p>
            <p>
              Total arrecadado (sem estornos):{' '}
              <strong className="text-base text-slate-900">{formatarMoeda(pagina.totalValor)}</strong>
            </p>
          </div>

          {pagina.itens.length === 0 ? (
            <p className="rounded-md border border-dashed border-slate-300 p-8 text-center text-sm text-slate-500">
              Nenhuma receita no filtro. Use “Nova receita” para lançar.
            </p>
          ) : (
            <table className="w-full border-collapse text-sm">
              <thead>
                <tr className="border-b border-slate-300 text-left text-slate-600">
                  <th className="py-2 pr-3 font-medium">Crédito</th>
                  <th className="py-2 pr-3 font-medium">Comp.</th>
                  <th className="py-2 pr-3 font-medium">UG</th>
                  <th className="py-2 pr-3 font-medium">Natureza</th>
                  <th className="py-2 pr-3 font-medium">Fonte</th>
                  <th className="py-2 pr-3 font-medium">Documento</th>
                  <th className="py-2 pr-3 text-right font-medium">Valor</th>
                  <th className="py-2 pr-3 font-medium">Situação</th>
                  <th className="py-2"><span className="sr-only">Ações</span></th>
                </tr>
              </thead>
              <tbody>
                {pagina.itens.map((a) => {
                  const estornada = a.situacao === 'ESTORNADA'
                  return (
                    <tr key={a.id} className={`border-b border-slate-100 ${estornada ? 'text-slate-400' : ''}`}>
                      <td className="py-1.5 pr-3 whitespace-nowrap">{formatarData(a.dataCredito)}</td>
                      <td className="py-1.5 pr-3">{MESES[a.competencia - 1].slice(0, 3)}</td>
                      <td className="py-1.5 pr-3 font-mono" title={a.unidadeGestora.descricao}>{a.unidadeGestora.codigo}</td>
                      <td className="py-1.5 pr-3" title={a.natureza.descricao}><span className="font-mono">{a.natureza.codigo}</span></td>
                      <td className="py-1.5 pr-3" title={a.fonte.descricao}><span className="font-mono">{a.fonte.codigo}</span></td>
                      <td className="py-1.5 pr-3">
                        {TIPOS_DOCUMENTO[a.tipoDocumento]}
                        {a.numeroDocumento ? ` ${a.numeroDocumento}` : ''}
                      </td>
                      <td className={`py-1.5 pr-3 text-right tabular-nums ${estornada ? 'line-through' : ''}`}>
                        {formatarMoeda(a.valor)}
                      </td>
                      <td className="py-1.5 pr-3" title={a.motivoEstorno ? `Motivo: ${a.motivoEstorno}` : undefined}>
                        {SITUACOES[a.situacao]}
                      </td>
                      <td className="py-1.5 text-right">
                        {!estornada && (
                          <button
                            type="button"
                            className="text-xs text-red-700 hover:underline"
                            onClick={() => setEstornando(a)}
                          >
                            Estornar
                          </button>
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          )}

          {ultimaPagina > 0 && (
            <nav className="flex items-center justify-end gap-2 text-sm" aria-label="Paginação">
              <button
                className={estiloBotaoSecundario}
                disabled={filtro.pagina === 0}
                onClick={() => setFiltro((f) => ({ ...f, pagina: f.pagina - 1 }))}
              >
                Anterior
              </button>
              <span>Página {filtro.pagina + 1} de {ultimaPagina + 1}</span>
              <button
                className={estiloBotaoSecundario}
                disabled={filtro.pagina >= ultimaPagina}
                onClick={() => setFiltro((f) => ({ ...f, pagina: f.pagina + 1 }))}
              >
                Próxima
              </button>
            </nav>
          )}
        </>
      )}

      {estornando && <DialogoEstorno receita={estornando} fechar={() => setEstornando(null)} />}
    </section>
  )
}

function DialogoEstorno({ receita, fechar }: { receita: Arrecadacao; fechar: () => void }) {
  const [motivo, setMotivo] = useState('')
  const estornar = useEstornarArrecadacao()
  const erro = estornar.error instanceof ErroApi ? estornar.error.message : estornar.error ? 'Não foi possível estornar.' : null

  return (
    <div className="fixed inset-0 z-10 flex items-center justify-center bg-slate-900/40">
      <div role="dialog" aria-modal="true" aria-labelledby="titulo-estorno" className="w-full max-w-md space-y-4 rounded-lg bg-white p-6 shadow-xl">
        <h2 id="titulo-estorno" className="text-lg font-semibold text-slate-800">Estornar receita</h2>
        <p className="text-sm text-slate-600">
          {formatarMoeda(receita.valor)} de {formatarData(receita.dataCredito)}, natureza {receita.natureza.codigo}.
          O lançamento fica registrado como estornado e sai dos totais.
        </p>
        <label className="block text-sm">
          <span className="mb-1 block font-medium text-slate-700">Motivo do estorno *</span>
          <textarea rows={3} className={estiloControle} value={motivo} onChange={(e) => setMotivo(e.target.value)} autoFocus />
        </label>
        {erro && <p role="alert" className="text-sm text-red-700">{erro}</p>}
        <div className="flex justify-end gap-2">
          <button type="button" className={estiloBotaoSecundario} onClick={fechar}>Cancelar</button>
          <button
            type="button"
            className="rounded-md bg-red-700 px-4 py-2 text-sm font-medium text-white hover:bg-red-800 disabled:opacity-50"
            disabled={!motivo.trim() || estornar.isPending}
            onClick={() => estornar.mutate({ id: receita.id, motivo }, { onSuccess: fechar })}
          >
            Confirmar estorno
          </button>
        </div>
      </div>
    </div>
  )
}
