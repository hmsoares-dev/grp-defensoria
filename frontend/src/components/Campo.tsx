import type { ReactNode } from 'react'

interface Props {
  rotulo: string
  id: string
  erro?: string
  obrigatorio?: boolean
  ajuda?: string
  children: ReactNode
  className?: string
}

/** Rótulo + controle + mensagem de erro, com acessibilidade (aria) ligada ao id do campo. */
export function Campo({ rotulo, id, erro, obrigatorio, ajuda, children, className }: Props) {
  return (
    <div className={className}>
      <label htmlFor={id} className="mb-1 block text-sm font-medium text-slate-700">
        {rotulo}
        {obrigatorio && <span className="text-red-600"> *</span>}
      </label>
      {children}
      {ajuda && !erro && <p className="mt-1 text-xs text-slate-500">{ajuda}</p>}
      {erro && (
        <p id={`${id}-erro`} role="alert" className="mt-1 text-xs text-red-700">
          {erro}
        </p>
      )}
    </div>
  )
}

export const estiloControle =
  'w-full rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm focus:border-emerald-600 focus:outline-none focus:ring-1 focus:ring-emerald-600 aria-[invalid=true]:border-red-500'

export const estiloBotaoPrimario =
  'rounded-md bg-emerald-700 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-800 disabled:opacity-50'

export const estiloBotaoSecundario =
  'rounded-md border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50'
