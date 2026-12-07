import { Link, Outlet } from '@tanstack/react-router'

const menu = [
  { para: '/', rotulo: 'Painel da receita' },
  { para: '/cadastros/naturezas', rotulo: 'Naturezas de receita' },
  { para: '/cadastros/fontes', rotulo: 'Fontes de recurso' },
] as const

export function Layout() {
  return (
    <div className="flex min-h-screen bg-white text-slate-900">
      <nav className="w-64 shrink-0 border-r border-slate-200 bg-slate-50 p-4">
        <p className="mb-6 text-sm font-semibold uppercase tracking-wide text-emerald-800">GRP · Receita</p>
        <ul className="space-y-1 text-sm">
          {menu.map((m) => (
            <li key={m.para}>
              <Link
                to={m.para}
                className="block rounded px-2 py-1.5 hover:bg-slate-200"
                activeProps={{ className: 'bg-emerald-100 font-medium text-emerald-900' }}
                activeOptions={{ exact: true }}
              >
                {m.rotulo}
              </Link>
            </li>
          ))}
        </ul>
      </nav>
      <main className="flex-1 p-8">
        <Outlet />
      </main>
    </div>
  )
}
