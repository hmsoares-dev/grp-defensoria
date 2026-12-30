<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, nextTick, reactive, ref } from 'vue'
import { formatarData, hojeIso } from '../receita/formato'
import { valeEm } from '../tabelas/listas'
import { atual, type CampoTipo, emUso, type FormatoCampo, FORMATOS, type Periodo, type PeriodoCampo, type PeriodoTipo, type TipoEquipamento, useMudarTipos, useTipos } from './tipos'

/** Tabelas > Tipos de equipamento: os tipos e, em cada um, os campos da tela dele. Tudo com início, fim e histórico. */
const $q = useQuasar()
const consulta = useTipos()
const { mudar, mudando } = useMudarTipos()
const hoje = hojeIso()
const podeAlterar = computed(() => consulta.data.value?.podeAlterar === true)
const tipos = computed(() => consulta.data.value?.tipos ?? [])
const escolhido = ref<number | null>(null)
const tipo = computed(() => tipos.value.find((t) => t.id === escolhido.value) ?? tipos.value[0])
const campos = computed(() => [...(tipo.value?.campos ?? [])].sort((a, b) => Number(emUso(b)) - Number(emUso(a)) || atual(a.periodos).ordem - atual(b.periodos).ordem))
const secaoCampos = ref<HTMLElement | null>(null)
async function verCampos(id: number) {
  escolhido.value = id
  await nextTick()
  secaoCampos.value?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
}

type ComPeriodos = { periodos: (Periodo & { nome: string })[] }
function situacao({ periodos }: ComPeriodos): string {
  const agora = periodos.find((p) => valeEm(p, hoje))
  const marcado = periodos.find((p) => p.inicio > hoje)
  if (marcado) return agora ? `Em uso. Muda em ${formatarData(marcado.inicio)}` : `Entra em ${formatarData(marcado.inicio)}`
  if (agora?.fim) return `Em uso até ${formatarData(agora.fim)}`
  return agora ? `Em uso desde ${formatarData(agora.inicio)}` : `Fora de uso desde ${formatarData(periodos[0].fim ?? '')}`
}
/** Mudança ou saída que ainda dá para cancelar. */
const temMarcada = ({ periodos: [p, anterior] }: ComPeriodos) => (p.inicio > hoje && !!anterior) || (!!p.fim && p.fim >= hoje)

const detalheTipo = (p: PeriodoTipo) => `${p.nome}. No menu: ${p.plural}. ${p.usaImei ? 'Tem IMEI' : 'Sem IMEI'}, ${p.usaLinha ? 'tem linha' : 'sem linha'}.`
const detalheCampo = (p: PeriodoCampo) =>
  [`${p.nome}, posição ${p.ordem}`, p.obrigatorio && 'obrigatório', p.unico && 'não pode repetir', p.noTermo ? 'aparece no termo' : 'não aparece no termo', p.opcoes.length && `opções: ${p.opcoes.join(', ')}`].filter(Boolean).join('; ') + '.'
const historico = ref<string | null>(null)

// ---------- Formulário ----------
type Alvo = { de: 'tipo'; tipo?: TipoEquipamento } | { de: 'campo'; campo?: CampoTipo }
const aberto = ref(false)
const alvo = ref<Alvo>({ de: 'tipo' })
const encerrando = ref(false)
const erro = ref<string | null>(null)
const form = reactive({
  nome: '', plural: '', usaImei: false, usaLinha: false,
  formato: 'TEXTO' as FormatoCampo, obrigatorio: false, unico: false, noTermo: true, ordem: 1 as number | string, opcoes: '',
  inicio: hoje, motivo: '',
})
const existente = computed(() => (alvo.value.de === 'tipo' ? alvo.value.tipo : alvo.value.campo))
const formato = computed(() => (alvo.value.de === 'campo' && alvo.value.campo?.formato) || form.formato)
const formatos = Object.entries(FORMATOS).map(([value, label]) => ({ value, label }))
const titulo = computed(() => {
  const nome = existente.value ? atual<Periodo & { nome: string }>(existente.value.periodos).nome : ''
  if (encerrando.value) return `Encerrar “${nome}”`
  if (nome) return `Mudar “${nome}”`
  return alvo.value.de === 'tipo' ? 'Incluir tipo de equipamento' : `Incluir campo em ${atual(tipo.value.periodos).nome}`
})
function abrir(a: Alvo, fim = false) {
  alvo.value = a
  encerrando.value = fim
  erro.value = null
  const base = { nome: '', plural: '', usaImei: false, usaLinha: false, obrigatorio: false, unico: false, noTermo: true, opcoes: '', formato: 'TEXTO' as FormatoCampo }
  const ordem = Math.max(0, ...campos.value.map((c) => atual(c.periodos).ordem)) + 1
  Object.assign(form, base, { ordem, inicio: hoje, motivo: '' })
  if (a.de === 'tipo' && a.tipo) {
    const { nome, plural, usaImei, usaLinha } = a.tipo.periodos[0]
    Object.assign(form, { nome, plural, usaImei, usaLinha })
  } else if (a.de === 'campo' && a.campo) {
    const { nome, obrigatorio, unico, noTermo, ordem: o, opcoes } = a.campo.periodos[0]
    Object.assign(form, { nome, obrigatorio, unico, noTermo, ordem: o, opcoes: opcoes.join('\n') })
  }
  aberto.value = true
}
const caminhoDe = (a: Alvo) => (a.de === 'tipo' ? (a.tipo ? `/${a.tipo.id}` : '') : a.campo ? `/campos/${a.campo.id}` : `/${tipo.value.id}/campos`)
const avisar = (message: string) => $q.notify({ message, color: 'primary', icon: 'sym_r_check_circle', timeout: 2500 })

async function salvar() {
  const a = alvo.value
  if (!encerrando.value && !form.nome.trim()) return void (erro.value = 'Informe o nome.')
  if (!encerrando.value && a.de === 'tipo' && !form.plural.trim()) return void (erro.value = 'Informe o nome no menu.')
  if (!form.inicio || !form.motivo.trim()) return void (erro.value = 'Informe a data e o motivo.')
  const { nome, plural, usaImei, usaLinha, obrigatorio, unico, noTermo, inicio, motivo } = form
  const simples = formato.value !== 'LISTA' && formato.value !== 'SIM_NAO'
  const caminho = caminhoDe(a)
  const r = encerrando.value
    ? await mudar(`${caminho}/fim`, { aPartirDe: inicio, motivo })
    : await mudar(
        existente.value ? `${caminho}/periodos` : caminho,
        a.de === 'tipo'
          ? { nome, plural, usaImei, usaLinha, inicio, motivo }
          : { formato: formato.value, nome, obrigatorio, unico: unico && simples, noTermo, ordem: Number(form.ordem) || null, opcoes: form.opcoes.split('\n'), inicio, motivo },
      )
  erro.value = r.erro
  if (r.erro) return
  aberto.value = false
  if (a.de === 'tipo' && !a.tipo) {
    void verCampos((r.resposta as TipoEquipamento).id)
    avisar('Tipo incluído. Agora inclua os campos que ele terá na tela.')
  } else avisar('Salvo.')
}
async function apagar(caminho: string, feito: string) {
  const { erro: falha } = await mudar(caminho)
  if (falha) $q.notify({ message: falha, color: 'negative' })
  else avisar(feito)
}
const excluir = (a: Alvo, nome: string) =>
  $q
    .dialog({
      title: `Excluir “${nome}”?`,
      message: 'Só para o que foi criado por engano e nunca usado.',
      cancel: { label: 'Voltar', outline: true, color: 'primary' },
      ok: { label: 'Excluir', unelevated: true, color: 'negative' },
    })
    .onOk(() => void apagar(caminhoDe(a), 'Excluído.'))

/** Linhas das duas tabelas têm as mesmas ações. */
const linhasTipos = computed(() =>
  tipos.value.map((t) => {
    const p = atual(t.periodos)
    return { chave: `t${t.id}`, alvo: { de: 'tipo', tipo: t } as Alvo, x: t, nome: p.nome, periodos: t.periodos.map((q) => ({ ...q, texto: detalheTipo(q) })), colunas: [p.plural, [p.usaImei && 'IMEI', p.usaLinha && 'linha'].filter(Boolean).join(' e ') || 'Não'] }
  }),
)
const linhasCampos = computed(() =>
  campos.value.map((c) => {
    const p = atual(c.periodos)
    return { chave: `c${c.id}`, alvo: { de: 'campo', campo: c } as Alvo, x: c, nome: p.nome, periodos: c.periodos.map((q) => ({ ...q, texto: detalheCampo(q) })), colunas: [FORMATOS[c.formato], [p.obrigatorio && 'Obrigatório', p.unico && 'Não pode repetir', p.noTermo && 'Aparece no termo'].filter(Boolean).join(', ')] }
  }),
)
const tabelas = computed(() => [
  { de: 'tipo' as const, titulos: ['Tipo', 'No menu', 'IMEI e linha'], linhas: linhasTipos.value },
  { de: 'campo' as const, titulos: ['Campo', 'Formato', 'Regras'], linhas: linhasCampos.value },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Tabelas</p>
      <h1 class="titulo-pagina">Tipos de equipamento</h1>
      <p class="texto-secundario q-mb-none">
        Cada tipo em uso ganha uma tela no módulo Equipamentos, com os campos que você definir aqui. Modelo, patrimônio, contrato e observação já vêm em todos.
        <template v-if="consulta.data.value && !podeAlterar">Só o Administrador e o Administrador Geral podem mudar.</template>
      </p>
    </header>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar os tipos.</p>

    <template v-else>
      <section v-for="tab in tabelas" :key="tab.de">
        <div :ref="(el) => { if (tab.de === 'campo') secaoCampos = el as HTMLElement | null }" class="topo">
          <h2 class="titulo-secao">{{ tab.de === 'tipo' ? 'Tipos' : `Campos de ${tipo ? atual(tipo.periodos).nome : ''}` }}</h2>
          <q-btn v-if="podeAlterar && (tab.de === 'tipo' || tipo)" unelevated no-caps color="primary" icon="sym_r_add" :label="tab.de === 'tipo' ? 'Incluir tipo' : 'Incluir campo'" @click="abrir({ de: tab.de })" />
        </div>
        <p v-if="!tab.linhas.length" class="vazio">Este tipo ainda não tem campos próprios.</p>
        <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
          <thead><tr><th v-for="t in tab.titulos" :key="t" class="text-left">{{ t }}</th><th class="text-left">Situação</th><th class="text-right">Ações</th></tr></thead>
          <tbody>
            <template v-for="l in tab.linhas" :key="l.chave">
              <tr :class="{ escolhido: tab.de === 'tipo' && l.x === tipo }">
                <td><span :class="{ 'texto-secundario': !emUso(l.x) }">{{ l.nome }}</span></td>
                <td v-for="(c, i) in l.colunas" :key="i">{{ c }}</td>
                <td>{{ situacao(l.x) }}</td>
                <td class="text-right">
                  <q-btn v-if="tab.de === 'tipo'" flat dense no-caps color="primary" label="Ver campos" :aria-label="`Ver campos: ${l.nome}`" @click="verCampos(l.x.id)" />
                  <template v-if="podeAlterar">
                    <q-btn v-if="temMarcada(l.x)" flat dense no-caps color="primary" label="Cancelar mudança" :aria-label="`Cancelar mudança: ${l.nome}`" @click="apagar(`${caminhoDe(l.alvo)}/marcada`, 'Mudança cancelada.')" />
                    <template v-else>
                      <q-btn flat dense no-caps color="primary" :label="emUso(l.x) || l.periodos[0].inicio > hoje ? 'Mudar' : 'Voltar a usar'" :aria-label="`Mudar: ${l.nome}`" @click="abrir(l.alvo)" />
                      <q-btn v-if="emUso(l.x)" flat dense no-caps color="primary" label="Encerrar" :aria-label="`Encerrar: ${l.nome}`" @click="abrir(l.alvo, true)" />
                    </template>
                    <q-btn v-if="!l.x.usado" flat dense no-caps color="negative" label="Excluir" :aria-label="`Excluir: ${l.nome}`" @click="excluir(l.alvo, l.nome)" />
                  </template>
                  <q-btn flat dense round color="primary" :icon="historico === l.chave ? 'sym_r_expand_less' : 'sym_r_history'" :aria-label="`Histórico: ${l.nome}`" :aria-expanded="historico === l.chave" @click="historico = historico === l.chave ? null : l.chave" />
                </td>
              </tr>
              <tr v-if="historico === l.chave">
                <td colspan="5" class="bg-creme">
                  <div v-for="p in l.periodos" :key="p.id" class="q-py-xs">
                    <strong>{{ formatarData(p.inicio) }} {{ p.fim ? `a ${formatarData(p.fim)}` : 'em diante' }}</strong>: {{ p.texto }}
                    <div class="texto-secundario">
                      {{ p.motivo }}<template v-if="p.motivoFim"> Fim: {{ p.motivoFim }}</template> Registrado por {{ p.registradoPor === 'migracao' ? 'Instalação do GRP' : p.registradoPor }}.
                    </div>
                  </div>
                </td>
              </tr>
            </template>
          </tbody>
        </q-markup-table>
      </section>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-tipo">
        <q-form novalidate @submit.prevent="salvar">
          <q-card-section>
            <h2 id="titulo-tipo" class="titulo-dialogo">{{ titulo }}</h2>
            <p v-if="encerrando" class="texto-secundario q-mb-none">Deixa de aparecer para novos cadastros. O que já foi registrado continua guardado.</p>
          </q-card-section>
          <q-card-section class="q-pt-none corpo">
            <div class="row q-col-gutter-md">
              <template v-if="!encerrando">
                <q-input v-model="form.nome" class="col-12 col-sm-6" label="Nome *" maxlength="60" :hint="alvo.de === 'tipo' ? 'Um só. Exemplo: Notebook' : 'Exemplo: Número de série'" outlined dense />
                <template v-if="alvo.de === 'tipo'">
                  <q-input v-model="form.plural" class="col-12 col-sm-6" label="Nome no menu *" maxlength="60" hint="Exemplo: Notebooks" outlined dense />
                  <div class="col-12 column">
                    <q-checkbox v-model="form.usaImei" dense label="Tem IMEI (o GRP confere o número)" />
                    <q-checkbox v-model="form.usaLinha" dense class="q-mt-sm" label="Tem número de linha e operadora" />
                  </div>
                </template>
                <template v-else>
                  <q-select v-if="!existente" v-model="form.formato" class="col-12 col-sm-6" :options="formatos" label="Formato *" hint="Não muda depois" emit-value map-options outlined dense />
                  <q-input v-model="form.ordem" class="col-12 col-sm-6" type="number" min="1" max="999" label="Posição na tela *" outlined dense />
                  <q-input v-if="formato === 'LISTA'" v-model="form.opcoes" class="col-12" type="textarea" rows="4" label="Opções, uma em cada linha *" outlined dense />
                  <div class="col-12 column">
                    <q-checkbox v-model="form.obrigatorio" dense label="Preenchimento obrigatório" />
                    <q-checkbox v-if="formato !== 'LISTA' && formato !== 'SIM_NAO'" v-model="form.unico" dense class="q-mt-sm" label="Não pode repetir em outro equipamento deste tipo" />
                    <q-checkbox v-model="form.noTermo" dense class="q-mt-sm" label="Aparece nos termos de recebimento e de devolução" />
                  </div>
                </template>
              </template>
              <q-input v-model="form.inicio" class="col-12 col-sm-6" type="date" stack-label :label="encerrando ? 'Deixa de ser usado em *' : 'Vale a partir de *'" :min="hoje" outlined dense />
              <q-input v-model="form.motivo" class="col-12" type="textarea" rows="2" label="Motivo *" maxlength="500" outlined dense />
            </div>
            <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline no-caps color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated no-caps color="primary" :label="encerrando ? 'Encerrar' : 'Salvar'" :loading="mudando" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.topo { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 8px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.escolhido td:first-child { box-shadow: inset 4px 0 0 var(--grp-interface); font-weight: 600; }
.dialogo { width: 100%; max-width: 620px; }
.corpo { max-height: 70vh; overflow-x: hidden; overflow-y: auto; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 1.5rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
