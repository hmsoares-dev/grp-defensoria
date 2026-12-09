import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ErroApi, postJson } from '../../api/cliente'
import { Campo, estiloBotaoPrimario, estiloBotaoSecundario, estiloControle } from '../../components/Campo'
import { hojeIso } from './formato'

export type TipoClassificacao = 'natureza' | 'fonte'

const CONFIG = {
  natureza: {
    titulo: 'Adicionar natureza de receita',
    caminho: '/naturezas-receita',
    formato: /^\d{4}\.\d{2}\.\d{2}$/,
    exemplo: '0000.00.00',
  },
  fonte: {
    titulo: 'Adicionar fonte de recurso',
    caminho: '/fontes-recurso',
    formato: /^\d{3}\.\d{3}\.\d{3}$/,
    exemplo: '000.000.000',
  },
} as const

function esquemaPara(tipo: TipoClassificacao) {
  const { formato, exemplo } = CONFIG[tipo]
  return z
    .object({
      codigo: z.string().trim().min(1, 'Informe o código').regex(formato, `Use o formato ${exemplo}`),
      descricao: z.string().trim().min(1, 'Informe a descrição').max(300, 'No máximo 300 caracteres'),
      analitica: z.boolean(),
      vigenciaInicio: z.string(),
      vigenciaFim: z.string(),
    })
    .superRefine((d, ctx) => {
      if (tipo !== 'natureza') return
      if (!d.vigenciaInicio) {
        ctx.addIssue({ code: 'custom', path: ['vigenciaInicio'], message: 'Informe o início da vigência' })
      }
      if (d.vigenciaFim && d.vigenciaInicio && d.vigenciaFim < d.vigenciaInicio) {
        ctx.addIssue({ code: 'custom', path: ['vigenciaFim'], message: 'O fim não pode ser anterior ao início' })
      }
    })
}

type Formulario = z.infer<ReturnType<typeof esquemaPara>>

interface Props {
  tipo: TipoClassificacao
  fechar: () => void
  aoSalvar?: (codigo: string) => void
}

/** Pop-up de inclusão de natureza de receita ou fonte de recurso. */
export function DialogoInclusaoClassificacao({ tipo, fechar, aoSalvar }: Props) {
  const { titulo, caminho, exemplo } = CONFIG[tipo]
  const [hoje] = useState(hojeIso)
  const cliente = useQueryClient()
  const incluir = useMutation({
    mutationFn: (corpo: unknown) => postJson<{ codigo: string }>(caminho, corpo),
    onSuccess: () => cliente.invalidateQueries({ queryKey: [caminho] }),
  })
  const [erroGeral, setErroGeral] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<Formulario>({
    resolver: zodResolver(esquemaPara(tipo)),
    defaultValues: { codigo: '', descricao: '', analitica: true, vigenciaInicio: hoje, vigenciaFim: '' },
  })

  async function salvar(d: Formulario) {
    setErroGeral(null)
    const corpo =
      tipo === 'natureza'
        ? {
            codigo: d.codigo,
            descricao: d.descricao,
            analitica: d.analitica,
            vigenciaInicio: d.vigenciaInicio,
            vigenciaFim: d.vigenciaFim || null,
          }
        : { codigo: d.codigo, descricao: d.descricao }
    try {
      const criado = await incluir.mutateAsync(corpo)
      aoSalvar?.(criado.codigo)
      fechar()
    } catch (e) {
      if (e instanceof ErroApi) {
        Object.entries(e.campos).forEach(([campo, msg]) => setError(campo as keyof Formulario, { message: msg }))
        setErroGeral(e.message)
      } else {
        setErroGeral('Não foi possível salvar. Tente novamente.')
      }
    }
  }

  return (
    <div className="fixed inset-0 z-10 flex items-center justify-center bg-slate-900/40">
      <form
        role="dialog"
        aria-modal="true"
        aria-labelledby="titulo-inclusao"
        noValidate
        onSubmit={handleSubmit(salvar)}
        onKeyDown={(e) => e.key === 'Escape' && fechar()}
        className="w-full max-w-lg space-y-4 rounded-lg bg-white p-6 shadow-xl"
      >
        <h2 id="titulo-inclusao" className="text-lg font-semibold text-slate-800">
          {titulo}
        </h2>

        <Campo rotulo="Código" id="codigo" obrigatorio erro={errors.codigo?.message} ajuda={`Formato ${exemplo}`}>
          <input
            id="codigo"
            autoFocus
            className={`${estiloControle} font-mono`}
            placeholder={exemplo}
            aria-invalid={!!errors.codigo}
            {...register('codigo')}
          />
        </Campo>

        <Campo rotulo="Descrição" id="descricao" obrigatorio erro={errors.descricao?.message}>
          <input id="descricao" className={estiloControle} aria-invalid={!!errors.descricao} {...register('descricao')} />
        </Campo>

        {tipo === 'natureza' && (
          <>
            <div className="grid grid-cols-2 gap-4">
              <Campo rotulo="Início da vigência" id="vigenciaInicio" obrigatorio erro={errors.vigenciaInicio?.message}>
                <input
                  id="vigenciaInicio"
                  type="date"
                  className={estiloControle}
                  aria-invalid={!!errors.vigenciaInicio}
                  {...register('vigenciaInicio')}
                />
              </Campo>
              <Campo rotulo="Fim da vigência" id="vigenciaFim" erro={errors.vigenciaFim?.message} ajuda="Deixe vazio se não tiver fim">
                <input
                  id="vigenciaFim"
                  type="date"
                  className={estiloControle}
                  aria-invalid={!!errors.vigenciaFim}
                  {...register('vigenciaFim')}
                />
              </Campo>
            </div>
            <label className="flex items-center gap-2 text-sm text-slate-700">
              <input type="checkbox" {...register('analitica')} />
              Analítica (pode receber lançamentos)
            </label>
          </>
        )}

        {erroGeral && (
          <p role="alert" className="text-sm text-red-700">
            {erroGeral}
          </p>
        )}

        <div className="flex justify-end gap-2">
          <button type="button" className={estiloBotaoSecundario} onClick={fechar}>
            Cancelar
          </button>
          <button type="submit" className={estiloBotaoPrimario} disabled={isSubmitting}>
            Salvar
          </button>
        </div>
      </form>
    </div>
  )
}
