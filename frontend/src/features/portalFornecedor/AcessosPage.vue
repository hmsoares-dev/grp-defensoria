<script setup lang="ts">
import { copyToClipboard, useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { z } from 'zod'
import { formatarDocumento } from '../../componentes/documento'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { validar } from '../../componentes/validacao'
import { useFornecedores } from '../contratos/contratos'
import { useAcesso } from '../inicio/usuario'
import { formatarInstante } from './comum'
import { type AcessoConvidado, type AcessoFornecedor, linkDoConvite, SITUACOES_ACESSO, useAcessosFornecedores, useMudarAcesso } from './portalFornecedor'

/** Portal do fornecedor › Acesso dos fornecedores: quem pode entrar no portal em nome de cada empresa. */
const $q = useQuasar()
const podeEditar = useAcesso('portal.acessos').editar
const lista = useAcessosFornecedores()
const { incluir, convidar, definirAtivo } = useMudarAcesso()
const fornecedores = useFornecedores(ref(''))
const opcoes = computed(() =>
  (fornecedores.data.value ?? []).filter((f) => f.ativo).map((f) => ({ value: f.id, label: `${f.nome} · ${formatarDocumento(f.documento)}` })),
)

const dialogo = ref(false)
const form = reactive({ fornecedorId: null as number | null, nome: '', email: '' })
const erros = ref<Record<string, string>>({})
const erro = ref<string | null>(null)
const esquema = z.object({
  fornecedorId: z.number('Escolha o fornecedor'),
  nome: z.string().trim().min(1, 'Informe o nome da pessoa'),
  email: z.email('Informe um e-mail válido'),
})

/** O convite aparece uma única vez: o GRP não guarda o código, só um resumo dele. */
const convidado = ref<AcessoConvidado | null>(null)
const mostrarConvite = ref(false)
const link = computed(() => (convidado.value ? linkDoConvite(convidado.value.convite) : ''))

function novo() {
  Object.assign(form, { fornecedorId: null, nome: '', email: '' })
  erros.value = {}
  erro.value = null
  dialogo.value = true
}

async function salvar() {
  erro.value = null
  form.email = form.email.trim()
  erros.value = validar(esquema, form)
  if (Object.keys(erros.value).length) return
  try {
    entregar(await incluir.mutateAsync({ ...form, fornecedorId: form.fornecedorId! }))
    dialogo.value = false
  } catch (e) {
    erro.value = e instanceof Error ? e.message : 'Não foi possível gravar.'
  }
}

function entregar(c: AcessoConvidado) {
  convidado.value = c
  mostrarConvite.value = true
}

async function tentar(acao: () => Promise<unknown>) {
  try {
    await acao()
  } catch (e) {
    $q.notify({ type: 'negative', message: e instanceof Error ? e.message : 'Não foi possível gravar.' })
  }
}

function gerarConvite(a: AcessoFornecedor) {
  const gerar = () => tentar(async () => entregar(await convidar.mutateAsync(a.id)))
  if (a.situacao !== 'COM_SENHA') return void gerar()
  $q.dialog({
    title: 'Gerar novo convite?',
    message: `A senha atual de ${a.nome} deixa de valer agora. A pessoa só volta a entrar depois de criar outra pelo convite.`,
    cancel: { label: 'Cancelar', flat: true },
    ok: { label: 'Gerar convite', unelevated: true, color: 'primary' },
  }).onOk(gerar)
}

function mudarAcesso(a: AcessoFornecedor, ativo: boolean) {
  const mudar = () => tentar(() => definirAtivo.mutateAsync({ id: a.id, ativo }))
  if (ativo) return void mudar()
  $q.dialog({
    title: 'Retirar o acesso?',
    message: `${a.nome} não entra mais no portal. As notas já enviadas continuam no GRP.`,
    cancel: { label: 'Cancelar', flat: true },
    ok: { label: 'Retirar acesso', unelevated: true, color: 'negative' },
  }).onOk(mudar)
}

function copiar() {
  copyToClipboard(link.value).then(
    () => $q.notify({ type: 'positive', message: 'Link copiado.' }),
    () => $q.notify({ type: 'negative', message: 'Não foi possível copiar. Selecione o link e copie.' }),
  )
}

const colunas = colunasOrdenaveis([
  { name: 'fornecedor', label: 'Fornecedor', field: 'fornecedor', align: 'left' as const },
  { name: 'nome', label: 'Pessoa', field: 'nome', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: (a: AcessoFornecedor) => SITUACOES_ACESSO[a.situacao], align: 'left' as const },
  { name: 'ultimo', label: 'Última entrada', field: 'ultimoAcessoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Portal do fornecedor</p>
        <h1 class="titulo-pagina">Acesso dos fornecedores</h1>
        <p class="texto-secundario q-my-none">Cada pessoa entra com o próprio e-mail, em nome de um fornecedor do cadastro de Contratos.</p>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_person_add" label="Dar acesso" @click="novo" />
    </header>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <p v-else-if="!lista.data.value?.length" class="texto-secundario">Nenhum fornecedor tem acesso ao portal ainda.</p>
    <q-table v-else class="tabela-grp" flat bordered dense :rows="lista.data.value" :columns="colunas" row-key="id" :pagination="{ rowsPerPage: 20 }" rows-per-page-label="Linhas por página">
      <template #body="{ row: a }: { row: AcessoFornecedor }">
        <q-tr :class="{ 'linha-estornada': a.situacao === 'SEM_ACESSO' }">
          <q-td>{{ a.fornecedor }}<div class="texto-secundario codigo">{{ formatarDocumento(a.documento) }}</div></q-td>
          <q-td>{{ a.nome }}<div class="texto-secundario">{{ a.email }}</div></q-td>
          <q-td>
            {{ SITUACOES_ACESSO[a.situacao] }}
            <div v-if="a.situacao === 'CONVIDADO' && a.conviteExpiraEm" class="texto-secundario">Convite vale até {{ formatarInstante(a.conviteExpiraEm) }}</div>
          </q-td>
          <q-td>{{ a.ultimoAcessoEm ? formatarInstante(a.ultimoAcessoEm) : '—' }}</q-td>
          <q-td class="text-right">
            <template v-if="podeEditar">
              <q-btn v-if="a.situacao === 'SEM_ACESSO'" flat dense color="primary" label="Devolver acesso" @click="mudarAcesso(a, true)" />
              <template v-else>
                <q-btn flat dense color="primary" label="Novo convite" @click="gerarConvite(a)" />
                <q-btn flat dense color="negative" label="Retirar" class="q-ml-sm" :aria-label="`Retirar o acesso de ${a.nome}`" @click="mudarAcesso(a, false)" />
              </template>
            </template>
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-form @submit.prevent="salvar">
          <q-card-section><h2 class="titulo-dialogo">Dar acesso ao portal</h2></q-card-section>
          <q-card-section class="q-pt-none q-gutter-y-sm">
            <SelectPesquisavel v-model="form.fornecedorId" :opcoes="opcoes" rotulo="Fornecedor *" vazio="Cadastre o fornecedor em Contratos" :error="!!erros.fornecedorId" :error-message="erros.fornecedorId" />
            <q-input v-model="form.nome" label="Nome da pessoa *" maxlength="150" outlined dense :error="!!erros.nome" :error-message="erros.nome" />
            <q-input v-model="form.email" type="email" label="E-mail da pessoa *" maxlength="90" outlined dense :error="!!erros.email" :error-message="erros.email" />
            <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
          </q-card-section>
          <q-card-actions align="right">
            <q-btn outline color="primary" label="Cancelar" @click="dialogo = false" />
            <q-btn type="submit" unelevated color="primary" label="Gerar convite" :loading="incluir.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>

    <q-dialog v-model="mostrarConvite" persistent>
      <q-card v-if="convidado" class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">Convite de {{ convidado.acesso.nome }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <p>
            O GRP ainda não envia e-mail. Copie este link e mande só para <strong>{{ convidado.acesso.email }}</strong>.
            <template v-if="convidado.acesso.conviteExpiraEm">Vale até {{ formatarInstante(convidado.acesso.conviteExpiraEm) }} e serve uma vez.</template>
          </p>
          <q-input :model-value="link" label="Link do convite" type="textarea" autogrow outlined readonly />
          <p class="texto-secundario q-mt-sm q-mb-none">O link não aparece de novo depois de fechar. Se perder, gere outro convite.</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" label="Fechar" @click="mostrarConvite = false" />
          <q-btn unelevated color="primary" icon="sym_r_content_copy" label="Copiar link" @click="copiar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 560px; max-width: 95vw; }
</style>
