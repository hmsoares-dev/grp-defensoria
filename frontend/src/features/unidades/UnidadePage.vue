<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { PAPEIS, type PapelResponsavel } from '../contratos/contratos'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import FormularioUnidade from './FormularioUnidade.vue'
import { type AcaoUnidade, useMudarUnidade, useUnidade, useUnidades } from './unidades'

/** Página da Unidade ou da Regional: dados, o que fica dentro dela, onde é usada e o histórico. */
const props = defineProps<{ id: number }>()
const router = useRouter()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('unidades')
const hoje = hojeIso()

const consulta = useUnidade(() => props.id)
const lista = useUnidades()
const mudar = useMudarUnidade()

const detalhe = computed(() => consulta.data.value)
const u = computed(() => detalhe.value?.unidade)
const oQue = computed(() => (u.value?.regional ? 'Regional' : 'Unidade'))
const emUso = computed(() => u.value?.situacao === 'EM_USO')

/** Na Regional, as Unidades dela; na Unidade, as que ficam logo dentro. As fora de uso só aparecem no próprio cadastro. */
const ligadas = computed(() =>
  (lista.data.value ?? []).filter((x) => x.situacao !== 'ENCERRADA' && (u.value?.regional ? x.regionalId : x.superiorId) === props.id),
)
const servicosFrota = computed(() => {
  const f = detalhe.value?.usos.frota
  if (!f) return []
  return [f.locacao && 'locação', f.aplicativo && 'aplicativo', f.combustivel && 'cartão combustível', f.veiculoProprio && 'veículo próprio'].filter(Boolean)
})
/** O encerramento aparece com data de fim; a mudança, como um período que ainda não começou. */
const marcada = computed(() => {
  const m = u.value?.mudancaMarcada
  if (!m) return null
  const p = detalhe.value!.periodos[0]
  return p.inicio === m
    ? `Mudança marcada para ${formatarData(m)}: ${p.nome}${p.endereco ? `, ${p.endereco}` : ''}.`
    : `Deixa de ser usada em ${formatarData(m)}: ${p.motivoFim}`
})

const alterando = ref(false)
const encerrando = ref(false)
const fim = reactive({ aPartirDe: hoje, motivo: '' })
const erroFim = ref<string | null>(null)

async function executar(acao: AcaoUnidade, mensagem: string): Promise<string | null> {
  try {
    await mudar.mutateAsync(acao)
    $q.notify({ message: mensagem, color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
    return null
  } catch (e) {
    return e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function abrirEncerramento() {
  Object.assign(fim, { aPartirDe: hoje, motivo: '' })
  erroFim.value = null
  encerrando.value = true
}
async function encerrar() {
  if (!fim.aPartirDe || !fim.motivo.trim()) return void (erroFim.value = 'Informe a data e o motivo.')
  erroFim.value = await executar({ tipo: 'encerrar', id: props.id, versao: detalhe.value!.versao, ...fim }, 'Salvo.')
  if (!erroFim.value) encerrando.value = false
}
async function cancelarMudanca() {
  const falha = await executar({ tipo: 'cancelar', id: props.id }, 'Mudança cancelada.')
  if (falha) $q.notify({ message: falha, color: 'negative' })
}
function confirmarExclusao() {
  const volta = u.value?.regional ? '/unidades/regionais' : '/unidades'
  $q.dialog({
    title: `Excluir ${u.value?.nome}?`,
    message: `Só para cadastro feito por engano. Se a ${oQue.value} já existiu, use “Deixar de usar” para manter o histórico.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    const falha = await executar({ tipo: 'excluir', id: props.id }, 'Excluída.')
    if (falha) $q.notify({ message: falha, color: 'negative' })
    else void router.push(volta)
  })
}
const papel = (p: string) => PAPEIS[p as PapelResponsavel] ?? p
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" :label="u?.regional ? 'Regionais' : 'Unidades'" :to="u?.regional ? '/unidades/regionais' : '/unidades'" />
      <p class="sobretitulo q-mt-sm">Unidades da Defensoria</p>
      <div class="cabecalho">
        <h1 class="titulo-pagina">
          {{ u?.nome ?? 'Unidade' }}
          <q-badge v-if="u && !emUso" color="grey-7" :label="u.situacao === 'FUTURA' ? 'Ainda não começou' : 'Fora de uso'" />
        </h1>
        <div v-if="u" class="botoes">
          <q-btn v-if="podeExcluir" flat no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="confirmarExclusao" />
          <template v-if="podeEditar">
            <q-btn v-if="emUso && !u.mudancaMarcada" outline no-caps color="primary" label="Deixar de usar" @click="abrirEncerramento" />
            <q-btn unelevated no-caps color="primary" icon="sym_r_edit" :label="u.situacao === 'ENCERRADA' ? 'Voltar a usar' : 'Alterar'" @click="alterando = true" />
          </template>
        </div>
      </div>
    </header>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" role="alert" class="aviso aviso--alerta">
      <q-icon name="sym_r_error" />Não foi possível carregar: {{ consulta.error.value.message }}
    </p>

    <template v-else-if="u && detalhe">
      <p v-if="marcada" role="status" class="aviso">
        <q-icon name="sym_r_event" /><span class="col">{{ marcada }}</span>
        <q-btn v-if="podeEditar" flat dense no-caps color="primary" label="Cancelar" aria-label="Cancelar mudança marcada" @click="cancelarMudanca" />
      </p>

      <dl class="dados bg-creme q-mt-lg">
        <div class="largo">
          <dt>Endereço</dt>
          <dd>{{ u.endereco ?? 'Sem endereço' }}<span v-if="u.endereco && !u.enderecoCompleto" class="texto-secundario"> (incompleto)</span></dd>
        </div>
        <div v-if="u.sigla"><dt>Sigla</dt><dd>{{ u.sigla }}</dd></div>
        <template v-if="!u.regional">
          <div><dt>Tipo</dt><dd>{{ u.tipoNome }}</dd></div>
          <div>
            <dt>Regional</dt>
            <dd>
              <router-link v-if="u.regionalId" :to="`/unidades/${u.regionalId}`">{{ u.regionalNome }}</router-link>
              <template v-else>Sem Regional</template>
            </dd>
          </div>
          <div>
            <dt>Fica dentro de</dt>
            <dd>
              <router-link v-if="u.superiorId" :to="`/unidades/${u.superiorId}`">{{ u.superiorNome }}</router-link>
              <template v-else>Nenhuma outra Unidade</template>
            </dd>
          </div>
          <div><dt>Portal do fornecedor</dt><dd>{{ u.noPortal ? 'Aparece para escolher' : 'Não aparece' }}</dd></div>
        </template>
        <div v-if="u.observacao" class="largo"><dt>Observação</dt><dd class="observacao">{{ u.observacao }}</dd></div>
      </dl>

      <section>
        <h2 class="titulo-secao">{{ u.regional ? 'Unidades desta Regional' : 'Unidades dentro desta' }} ({{ ligadas.length }})</h2>
        <p v-if="!ligadas.length" class="texto-secundario">Nenhuma.</p>
        <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
          <thead><tr><th class="text-left">Unidade</th><th class="text-left">Tipo</th><th class="text-left">Endereço</th></tr></thead>
          <tbody>
            <tr v-for="x in ligadas" :key="x.id">
              <td>
                <router-link :to="`/unidades/${x.id}`">{{ x.nome }}</router-link>
                <span v-if="u.regional && x.superiorNome" class="texto-secundario"> · dentro de {{ x.superiorNome }}</span>
              </td>
              <td>{{ x.tipoNome }}</td>
              <td>{{ x.endereco ?? '—' }}</td>
            </tr>
          </tbody>
        </q-markup-table>
      </section>

      <template v-if="!u.regional">
        <section v-if="detalhe.usos.imoveis">
          <h2 class="titulo-secao">Imóveis ({{ detalhe.usos.imoveis.length }})</h2>
          <p v-if="!detalhe.usos.imoveis.length" class="texto-secundario">Nenhum. A ligação é feita no cadastro do imóvel, no módulo Imóveis.</p>
          <ul v-else class="usos">
            <li v-for="i in detalhe.usos.imoveis" :key="i.id">
              <router-link :to="`/imoveis/${i.id}`">{{ i.nome }}</router-link> · {{ i.tipo }} · {{ i.endereco }}
              <q-badge v-if="!i.ativo" color="grey-7" label="Fora de uso" />
            </li>
          </ul>
        </section>

        <section v-if="detalhe.usos.responsaveis">
          <h2 class="titulo-secao">Gestores e fiscais de contrato ({{ detalhe.usos.responsaveis.length }})</h2>
          <p v-if="!detalhe.usos.responsaveis.length" class="texto-secundario">Nenhum. A Unidade do gestor ou fiscal é escolhida no contrato, em Gestores e fiscais.</p>
          <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
            <thead><tr><th class="text-left">Servidor</th><th class="text-left">Função</th><th class="text-left">Contrato</th><th class="text-left">Período</th></tr></thead>
            <tbody>
              <tr v-for="(r, n) in detalhe.usos.responsaveis" :key="n" :class="{ 'texto-secundario': !r.vigente }">
                <td>{{ r.nome }}</td>
                <td>{{ papel(r.papel) }}{{ r.substituto ? ' (substituto)' : '' }}</td>
                <td><router-link :to="`/contratos/${r.contratoId}`">{{ r.contrato }}</router-link> · {{ r.objeto }}</td>
                <td>{{ r.inicio ? `desde ${formatarData(r.inicio)}` : '' }}{{ r.fim ? ` até ${formatarData(r.fim)}` : '' }}</td>
              </tr>
            </tbody>
          </q-markup-table>
        </section>

        <section v-if="detalhe.usos.verFrota">
          <h2 class="titulo-secao">Frota</h2>
          <p class="q-mb-none" :class="{ 'texto-secundario': !detalhe.usos.frota }">
            <template v-if="detalhe.usos.frota">
              {{ servicosFrota.length ? `Dispõe de ${servicosFrota.join(', ')}` : 'Sem serviço marcado' }}.
              Veículos: {{ detalhe.usos.frota.veiculos }}.
            </template>
            <template v-else>Não está na Frota. Inclua em Frota › Unidades e serviços.</template>
          </p>
        </section>
      </template>

      <section>
        <h2 class="titulo-secao">Histórico</h2>
        <q-markup-table flat bordered dense wrap-cells class="tabela-grp">
          <thead><tr><th class="text-left">Período</th><th class="text-left">Dados</th><th class="text-left">Motivo</th></tr></thead>
          <tbody>
            <tr v-for="p in detalhe.periodos" :key="p.id">
              <td class="text-no-wrap">
                {{ p.fim ? `${formatarData(p.inicio)} a ${formatarData(p.fim)}` : `desde ${formatarData(p.inicio)}` }}
              </td>
              <td>
                <strong>{{ p.nome }}</strong>
                <div>{{ p.endereco ?? 'Sem endereço' }}</div>
                <div class="texto-secundario">
                  {{ [p.tipoNome, p.superiorNome && `dentro de ${p.superiorNome}`, p.regionalNome && `Regional: ${p.regionalNome}`].filter(Boolean).join(' · ') }}
                </div>
              </td>
              <td>
                {{ p.motivo }} <span class="texto-secundario">({{ p.criadoPor }})</span>
                <div v-if="p.motivoFim">Deixou de ser usada: {{ p.motivoFim }}</div>
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </section>
    </template>

    <q-dialog v-model="alterando">
      <FormularioUnidade v-if="detalhe" :detalhe="detalhe" @fechar="alterando = false" @salvo="alterando = false" />
    </q-dialog>
    <q-dialog v-model="encerrando">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-encerrar">
        <q-card-section><h2 id="titulo-encerrar" class="titulo-dialogo">Deixar de usar {{ u?.nome }}</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <p class="texto-secundario q-mb-none">Deixa de aparecer para escolher nas telas. O que já foi registrado com ela não muda.</p>
          <q-input v-model="fim.aPartirDe" type="date" stack-label label="Não é mais usada a partir de *" outlined dense />
          <q-input v-model="fim.motivo" label="Motivo *" maxlength="500" outlined dense />
          <p v-if="erroFim" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroFim }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="encerrando = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="mudar.isPending.value" @click="encerrar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.botoes { display: flex; flex-wrap: wrap; gap: 8px; }
.cabecalho { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.dialogo { width: 520px; max-width: 95vw; }
.dados { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; margin: 12px 0 0; padding: 16px; border-radius: 8px; }
.dados .largo { grid-column: 1 / -1; }
.dados dt { color: var(--grp-texto-secundario); font-size: 0.85em; }
.dados dd { margin: 0; }
.observacao { white-space: pre-line; }
.usos { margin: 0; padding-left: 1.2rem; }
</style>
