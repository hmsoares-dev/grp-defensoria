import { Link, Outlet } from '@tanstack/react-router'

const secoes = [
  { titulo: 'Início', itens: [{ para: '/', rotulo: 'Painel da receita', exato: true }] },
  {
    titulo: 'Execução',
    itens: [
      { para: '/receitas', rotulo: 'Receitas arrecadadas', exato: true },
      { para: '/receitas/nova', rotulo: 'Nova receita', exato: true },
    ],
  },
  {
    titulo: 'Cadastros',
    itens: [
      { para: '/cadastros/naturezas', rotulo: 'Naturezas de receita', exato: true },
      { para: '/cadastros/fontes', rotulo: 'Fontes de recurso', exato: true },
    ],
  },
] as const

export function Layout() {
  return (
    <div className="flex min-h-screen bg-white text-slate-900">
      <nav className="w-64 shrink-0 border-r border-slate-200 bg-slate-50 p-4" aria-label="Menu principal">
        <p className="mb-6 text-sm font-semibold uppercase tracking-wide text-emerald-800">GRP · Receita</p>
        {secoes.map((s) => (
          <div key={s.titulo} className="mb-5">
            <p className="mb-1 px-2 text-xs font-medium uppercase tracking-wide text-slate-500">{s.titulo}</p>
            <ul className="space-y-0.5 text-sm">
              {s.itens.map((m) => (
                <li key={m.para}>
                  <Link
                    to={m.para}
                    className="block rounded px-2 py-1.5 hover:bg-slate-200"
                    activeProps={{ className: 'bg-emerald-100 font-medium text-emerald-900' }}
                    activeOptions={{ exact: m.exato }}
                  >
                    {m.rotulo}
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </nav>
      <main className="flex-1 p-8">
        <Outlet />
      </main>
    </div>
  )
}
