import { zodResolver } from '@hookform/resolvers/zod'
import { Link, useNavigate } from '@tanstack/react-router'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { z } from 'zod'
import { ErroApi } from '../../api/cliente'
import { Campo, estiloBotaoPrimario, estiloBotaoSecundario, estiloControle } from '../../components/Campo'
import {
  TIPOS_DOCUMENTO,
  type TipoDocumento,
  useFontes,
  useNaturezas,
  useRegistrarArrecadacao,
  useUnidadesGestoras,
} from './arrecadacao'
import { formatarMoeda, hojeIso, lerValor, MESES } from './formato'

const esquema = z
  .object({
    unidadeGestoraId: z.string().min(1, 'Informe a Unidade Gestora'),
    dataCredito: z.string().min(1, 'Informe a data do crédito'),
    competencia: z.string().min(1, 'Informe o mês de competência'),
    naturezaId: z.string().min(1, 'Informe a natureza de receita'),
    fonteId: z.string().min(1, 'Informe a fonte de recurso'),
    valor: z.string().min(1, 'Informe o valor'),
    tipoDocumento: z.string().min(1, 'Informe o tipo de documento'),
    numeroDocumento: z.string().max(60, 'Máximo de 60 caracteres'),
    historico: z.string().max(500, 'Máximo de 500 caracteres'),
  })
  .superRefine((d, ctx) => {
    const valor = lerValor(d.valor)
    if (d.valor && (Number.isNaN(valor) || valor <= 0)) {
      ctx.addIssue({ code: 'custom', path: ['valor'], message: 'Valor inválido. Use o formato 1.234,56' })
    }
    if (d.dataCredito && d.dataCredito > hojeIso()) {
      ctx.addIssue({ code: 'custom', path: ['dataCredito'], message: 'A data do crédito não pode ser futura' })
    }
  })

type Formulario = z.infer<typeof esquema>

export function NovaReceitaPage() {
  const navegar = useNavigate()
  const unidades = useUnidadesGestoras()
  const naturezas = useNaturezas()
  const fontes = useFontes()
  const registrar = useRegistrarArrecadacao()
  const [hoje] = useState(hojeIso)

  const {
    register,
    handleSubmit,
    control,
    setValue,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<Formulario>({
    resolver: zodResolver(esquema),
    defaultValues: {
      unidadeGestoraId: '',
      dataCredito: hoje,
      competencia: String(Number(hoje.slice(5, 7))),
      naturezaId: '',
      fonteId: '',
      valor: '',
      tipoDocumento: 'DEPOSITO',
      numeroDocumento: '',
      historico: '',
    },
  })

  const valorDigitado = lerValor(useWatch({ control, name: 'valor' }) ?? '')

  async function salvar(d: Formulario, continuar: boolean) {
    try {
      await registrar.mutateAsync({
        unidadeGestoraId: Number(d.unidadeGestoraId),
        dataCredito: d.dataCredito,
        competencia: Number(d.competencia),
        naturezaId: Number(d.naturezaId),
        fonteId: Number(d.fonteId),
        valor: lerValor(d.valor),
        tipoDocumento: d.tipoDocumento as TipoDocumento,
        numeroDocumento: d.numeroDocumento,
        historico: d.historico,
      })
      if (continuar) {
        // mantém UG, data, competência, natureza e fonte para agilizar lançamentos em sequência
        setValue('valor', '')
        setValue('numeroDocumento', '')
        setValue('historico', '')
        document.getElementById('valor')?.focus()
      } else {
        await navegar({ to: '/receitas', search: { salvo: 1 } })
      }
    } catch (e) {
      const erro = e instanceof ErroApi ? e : new ErroApi(0, 'Não foi possível salvar. Tente de novo.')
      Object.entries(erro.campos).forEach(([campo, msg]) =>
        setError(campo as keyof Formulario, { message: msg }),
      )
      setError('root', { message: erro.message })
    }
  }

  const aria = (campo: keyof Formulario) => ({
    'aria-invalid': errors[campo] ? true : undefined,
    'aria-describedby': errors[campo] ? `${campo}-erro` : undefined,
  })

  return (
    <section className="max-w-3xl space-y-6">
      <header>
        <p className="text-xs uppercase tracking-wide text-slate-500">Execução · Receitas arrecadadas</p>
        <h1 className="text-xl font-semibold text-slate-800">Nova receita</h1>
      </header>

      {registrar.isSuccess && (
        <p role="status" className="rounded-md bg-emerald-50 px-4 py-2 text-sm text-emerald-800">
          Receita de {formatarMoeda(registrar.data.valor)} salva. Preencha a próxima.
        </p>
      )}
      {errors.root && (
        <p role="alert" className="rounded-md bg-red-50 px-4 py-2 text-sm text-red-800">
          {errors.root.message}
        </p>
      )}

      <form className="grid grid-cols-2 gap-4" onSubmit={handleSubmit((d) => salvar(d, false))} noValidate>
        <Campo rotulo="Unidade Gestora" id="unidadeGestoraId" obrigatorio erro={errors.unidadeGestoraId?.message}
          className="col-span-2">
          <select id="unidadeGestoraId" className={estiloControle} {...register('unidadeGestoraId')} {...aria('unidadeGestoraId')}>
            <option value="">Selecione…</option>
            {unidades.data?.map((u) => (
              <option key={u.id} value={u.id}>{u.codigo} - {u.nome}</option>
            ))}
          </select>
        </Campo>

        <Campo rotulo="Data do crédito" id="dataCredito" obrigatorio erro={errors.dataCredito?.message}>
          <input
            id="dataCredito"
            type="date"
            max={hoje}
            className={estiloControle}
            {...register('dataCredito', {
              onChange: (e) => {
                const mes = Number(String(e.target.value).slice(5, 7))
                if (mes) setValue('competencia', String(mes))
              },
            })}
            {...aria('dataCredito')}
          />
        </Campo>

        <Campo rotulo="Mês de competência" id="competencia" obrigatorio erro={errors.competencia?.message}
          ajuda="Preenchido pela data do crédito; altere se for de outro mês">
          <select id="competencia" className={estiloControle} {...register('competencia')} {...aria('competencia')}>
            {MESES.map((m, i) => (
              <option key={m} value={i + 1}>{m}</option>
            ))}
          </select>
        </Campo>

        <Campo rotulo="Natureza de receita" id="naturezaId" obrigatorio erro={errors.naturezaId?.message}
          className="col-span-2">
          <select id="naturezaId" className={estiloControle} {...register('naturezaId')} {...aria('naturezaId')}>
            <option value="">Selecione…</option>
            {naturezas.data?.map((n) => (
              <option key={n.id} value={n.id}>{n.codigo} - {n.descricao}</option>
            ))}
          </select>
        </Campo>

        <Campo rotulo="Fonte de recurso" id="fonteId" obrigatorio erro={errors.fonteId?.message} className="col-span-2">
          <select id="fonteId" className={estiloControle} {...register('fonteId')} {...aria('fonteId')}>
            <option value="">Selecione…</option>
            {fontes.data?.map((f) => (
              <option key={f.id} value={f.id}>{f.codigo} - {f.descricao}</option>
            ))}
          </select>
        </Campo>

        <Campo rotulo="Tipo de documento" id="tipoDocumento" obrigatorio erro={errors.tipoDocumento?.message}>
          <select id="tipoDocumento" className={estiloControle} {...register('tipoDocumento')} {...aria('tipoDocumento')}>
            {Object.entries(TIPOS_DOCUMENTO).map(([valor, rotulo]) => (
              <option key={valor} value={valor}>{rotulo}</option>
            ))}
          </select>
        </Campo>

        <Campo rotulo="Número do documento" id="numeroDocumento" erro={errors.numeroDocumento?.message}
          ajuda="O mesmo documento não pode ser lançado duas vezes na UG">
          <input id="numeroDocumento" className={estiloControle} {...register('numeroDocumento')} {...aria('numeroDocumento')} />
        </Campo>

        <Campo rotulo="Valor (R$)" id="valor" obrigatorio erro={errors.valor?.message}
          ajuda={!Number.isNaN(valorDigitado) && valorDigitado > 0 ? formatarMoeda(valorDigitado) : 'Ex.: 1.234,56'}>
          <input id="valor" inputMode="decimal" placeholder="0,00" className={`${estiloControle} text-right`}
            {...register('valor')} {...aria('valor')} />
        </Campo>

        <Campo rotulo="Histórico" id="historico" erro={errors.historico?.message} className="col-span-2">
          <textarea id="historico" rows={3} className={estiloControle} {...register('historico')} {...aria('historico')} />
        </Campo>

        <div className="col-span-2 flex gap-3 pt-2">
          <button type="submit" className={estiloBotaoPrimario} disabled={isSubmitting}>
            Salvar
          </button>
          <button
            type="button"
            className={estiloBotaoSecundario}
            disabled={isSubmitting}
            onClick={handleSubmit((d) => salvar(d, true))}
          >
            Salvar e lançar outra
          </button>
          <Link to="/receitas" className={`${estiloBotaoSecundario} ml-auto`}>
            Cancelar
          </Link>
        </div>
      </form>
    </section>
  )
}
