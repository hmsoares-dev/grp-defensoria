<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, nextTick, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { FAMILIAS, type NomeLetra } from '../../tema/letras'
import { contraste } from '../../tema/temas'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { formatarData, hojeIso, lerValor } from '../receita/formato'
import { numeroComUnidade, opcaoDe, type RegraSistema, useCancelarMudanca, useMudarRegra, useRegrasSistema, type VigenciaRegra, vigenteEm } from './regras'

/** Regras do GRP que o Administrador muda aqui, sem alterar o código. A regra anterior fica no histórico. */
const $q = useQuasar()
const consulta = useRegrasSistema()
const mudar = useMudarRegra()
const cancelar = useCancelarMudanca()

const hoje = hojeIso()
const regras = computed(() =>
  (consulta.data.value?.regras ?? []).map((r) => {
    const vigente = vigenteEm(r, hoje)
    const marcada = r.vigencias.find((v) => v.inicio > hoje)
    return { regra: r, vigente, marcada, opcao: opcaoDe(r, vigente?.valor) }
  }),
)
/** Regras do mesmo módulo juntas, na ordem em que a API manda. */
const grupos = computed(() => {
  const nomes = [...new Set(regras.value.map((r) => r.regra.modulo))]
  return nomes.map((nome) => ({ nome, regras: regras.value.filter((r) => r.regra.modulo === nome) }))
})
const podeAlterar = computed(() => consulta.data.value?.podeAlterar === true)

const editando = ref<RegraSistema | null>(null)
const aberto = computed({ get: () => editando.value !== null, set: (v) => { if (!v) editando.value = null } })
const form = reactive({ valor: '', inicio: '', motivo: '' })
const erro = ref<string | null>(null)

function abrir(r: RegraSistema, atual: string | undefined) {
  editando.value = r
  Object.assign(form, { valor: r.numero && atual ? Number(atual).toLocaleString('pt-BR', { useGrouping: r.numero.casas > 0, minimumFractionDigits: r.numero.unidade === 'REAIS' ? 2 : 0, maximumFractionDigits: r.numero.casas }) : (atual ?? ''), inicio: hoje, motivo: '' })
  erro.value = null
}

const campoModelo = ref<{ nativeEl: HTMLTextAreaElement; focus: () => void } | null>(null)
/** Põe {marcador} onde está o cursor. */
function porMarcador(nome: string) {
  const el = campoModelo.value?.nativeEl
  const marcador = `{${nome}}`
  const [i, f] = [el?.selectionStart ?? form.valor.length, el?.selectionEnd ?? form.valor.length]
  form.valor = form.valor.slice(0, i) + marcador + form.valor.slice(f)
  void nextTick(() => {
    campoModelo.value?.focus()
    el?.setSelectionRange(i + marcador.length, i + marcador.length)
  })
}

const COR = /^#[0-9A-F]{6}$/

/** A cor digitada junto com as outras do tema que valem na data escolhida, com o contraste de cada par. */
const pares = computed(() => {
  const r = editando.value
  const cor = form.valor.trim().toUpperCase()
  if (!r?.cor || !COR.test(cor)) return []
  const ehFundo = r.cor.chave.startsWith('fundo') || r.cor.chave === 'primario' || r.cor.chave === 'alerta'
  return r.cor.pares.flatMap((p) => {
    const outra = (consulta.data.value?.regras ?? []).find((x) => x.codigo === p.regra)
    const corOutra = outra && vigenteEm(outra, form.inicio || hoje)?.valor
    if (!outra || !corOutra) return []
    const outraEhFundo = outra.cor?.chave.startsWith('fundo') || (!ehFundo && outra.cor?.chave !== 'textoSobrePrimario')
    const valor = contraste(cor, corOutra)
    return [{ nome: outra.nome, minimo: p.minimo, valor, ok: valor >= p.minimo, texto: outraEhFundo ? cor : corOutra, fundo: outraEhFundo ? corOutra : cor }]
  })
})
/** Arredonda para baixo: 4,49 não pode aparecer como 4,5. */
const umaCasa = (n: number) => (Math.floor(n * 10) / 10).toLocaleString('pt-BR', { minimumFractionDigits: 1 })

/** Unidade que vem antes do número; as outras vêm depois. */
const PREFIXOS: Record<string, string | undefined> = { REAIS: 'R$', DIA_DO_MES: 'dia' }

const faixa = (r: RegraSistema) => (r.numero ? `de ${numeroComUnidade(r.numero, r.numero.minimo)} a ${numeroComUnidade(r.numero, r.numero.maximo)}` : '')

async function salvar() {
  const r = editando.value
  if (!r) return
  if (!form.inicio || !form.motivo.trim()) {
    erro.value = 'Informe a data de início e o motivo.'
    return
  }
  let valor = form.valor
  if (r.numero) {
    const n = lerValor(valor)
    if (Number.isNaN(n) || n < r.numero.minimo || n > r.numero.maximo || (r.numero.casas === 0 && !Number.isInteger(n))) {
      erro.value = `Informe um número${r.numero.casas === 0 ? ' inteiro' : ''} ${faixa(r)}.`
      return
    }
    valor = String(n)
  }
  if (r.texto) {
    valor = valor.trim()
    if (!valor) {
      erro.value = `Informe a pasta ou ${r.texto.padrao}.`
      return
    }
  }
  if (r.modelo) {
    valor = valor.trim()
    if (!valor) {
      erro.value = 'Escreva o texto do termo.'
      return
    }
  }
  if (r.cor) {
    valor = valor.trim().toUpperCase()
    if (!COR.test(valor)) {
      erro.value = 'Informe a cor no formato #RRGGBB, como #12493C.'
      return
    }
  }
  try {
    await mudar.mutateAsync({ codigo: r.codigo, dados: { valor, inicio: form.inicio, motivo: form.motivo.trim() } })
    editando.value = null
    $q.notify({ message: 'Regra salva.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function desistir(r: RegraSistema) {
  try {
    await cancelar.mutateAsync(r.codigo)
    $q.notify({ message: 'Mudança cancelada. A regra atual continua.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2500 })
  } catch (e) {
    $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível cancelar.', color: 'negative' })
  }
}

const colunas = (r: RegraSistema) =>
  colunasOrdenaveis([
    { name: 'inicio', label: 'Início', field: 'inicio', align: 'left' as const },
    { name: 'fim', label: 'Fim', field: (v: VigenciaRegra) => v.fim ?? '9999', align: 'left' as const },
    { name: 'opcao', label: 'Regra', field: (v: VigenciaRegra) => opcaoDe(r, v.valor).nome, align: 'left' as const },
    { name: 'motivo', label: 'Motivo', field: 'motivo', align: 'left' as const },
    { name: 'registro', label: 'Registrada por', field: 'registradoPor', align: 'left' as const },
  ])
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Tabelas</p>
      <h1 class="titulo-pagina">Regras do sistema</h1>
    </header>
    <p class="texto-secundario q-mb-none">
      Como o GRP se comporta em cada situação. A mudança vale a partir da data escolhida, e o que já foi lançado não muda.
      <template v-if="consulta.data.value && !podeAlterar">Só o Administrador e o Administrador Geral podem mudar.</template>
    </p>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar as regras.</p>

    <q-expansion-item
      v-for="(g, i) in grupos"
      :key="g.nome"
      :label="g.nome"
      :caption="g.regras.length === 1 ? '1 regra' : `${g.regras.length} regras`"
      :default-opened="i === 0"
      header-class="grupo bg-creme"
    >
      <div class="q-gutter-y-md q-pt-md">
        <q-card v-for="{ regra, vigente, marcada, opcao } in g.regras" :key="regra.codigo" flat bordered>
          <q-card-section class="row items-start justify-between q-col-gutter-md">
            <div class="col-12 col-sm">
              <h3 class="titulo-regra">{{ regra.nome }}</h3>
              <p class="texto-secundario q-mb-sm">{{ regra.descricao }}</p>
              <p class="q-mb-none"><span v-if="regra.cor" class="amostra" :style="{ background: opcao.valor }" /><strong>{{ opcao.nome }}</strong><template v-if="vigente">, desde {{ formatarData(vigente.inicio) }}</template></p>
              <p v-if="opcao.explicacao" class="q-mb-none">{{ opcao.explicacao }}</p>
              <details v-if="regra.modelo && vigente" class="modelo"><summary>Ver o texto</summary><div class="modelo__texto">{{ vigente.valor }}</div></details>
            </div>
            <div v-if="podeAlterar && !marcada" class="col-auto">
              <q-btn outline color="primary" icon="sym_r_edit" label="Mudar regra" :aria-label="`Mudar regra: ${regra.nome}`" @click="abrir(regra, vigente?.valor)" />
            </div>
          </q-card-section>
          <q-card-section v-if="marcada" class="q-pt-none">
            <div class="aviso">
              <q-icon name="sym_r_event" />
              <span class="col">A partir de {{ formatarData(marcada.inicio) }}: <span v-if="regra.cor" class="amostra" :style="{ background: marcada.valor }" /><strong>{{ opcaoDe(regra, marcada.valor).nome }}</strong><details v-if="regra.modelo && marcada" class="modelo"><summary>Ver o texto</summary><div class="modelo__texto">{{ marcada.valor }}</div></details></span>
              <q-btn v-if="podeAlterar" flat dense no-caps color="primary" label="Cancelar mudança" :loading="cancelar.isPending.value" @click="desistir(regra)" />
            </div>
          </q-card-section>
          <q-expansion-item :label="`Histórico (${regra.vigencias.length})`" header-class="texto-secundario" dense>
            <q-table class="tabela-grp" flat dense :rows="regra.vigencias" :columns="colunas(regra)" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
              <template #body="{ row: v }: { row: VigenciaRegra }">
                <q-tr>
                  <q-td class="text-no-wrap">{{ formatarData(v.inicio) }}</q-td>
                  <q-td class="text-no-wrap">{{ v.fim ? formatarData(v.fim) : 'Sem fim' }}</q-td>
                  <q-td class="quebra"><span v-if="regra.cor" class="amostra" :style="{ background: v.valor }" />{{ opcaoDe(regra, v.valor).nome }}<details v-if="regra.modelo && v" class="modelo"><summary>Ver o texto</summary><div class="modelo__texto">{{ v.valor }}</div></details></q-td>
                  <q-td class="quebra">{{ v.motivo }}</q-td>
                  <q-td>{{ v.registradoPor === 'migracao' ? 'Instalação do GRP' : v.registradoPor }}</q-td>
                </q-tr>
              </template>
            </q-table>
          </q-expansion-item>
        </q-card>
      </div>
    </q-expansion-item>

    <q-dialog v-model="aberto">
      <q-card v-if="editando" class="dialogo" :class="{ largo: editando.modelo }" role="dialog" aria-labelledby="titulo-regra">
        <q-form novalidate @submit.prevent="salvar">
          <q-card-section>
            <h2 id="titulo-regra" class="titulo-dialogo">{{ editando.nome }}</h2>
            <p class="texto-secundario q-mb-none">{{ editando.descricao }}</p>
          </q-card-section>
          <q-card-section class="q-pt-none">
            <q-input
              v-if="editando.numero"
              v-model="form.valor"
              label="Novo valor *"
              inputmode="decimal"
              :prefix="PREFIXOS[editando.numero.unidade]"
              :suffix="PREFIXOS[editando.numero.unidade] ? undefined : editando.numero.textoUnidade"
              :hint="`Aceita ${faixa(editando)}`"
              outlined
              dense
            />
            <q-input
              v-else-if="editando.texto"
              v-model="form.valor"
              label="Nova pasta *"
              :maxlength="editando.texto.maximo"
              :hint="`Caminho completo, como E:\\copias-grp, ou ${editando.texto.padrao}`"
              outlined
              dense
            />
            <template v-else-if="editando.modelo">
              <q-input ref="campoModelo" v-model="form.valor" type="textarea" rows="14" label="Novo texto *" :maxlength="editando.modelo.maximo" outlined dense />
              <p class="texto-secundario q-mt-sm q-mb-xs">
                O que está entre chaves é trocado pelo dado do aparelho e da pessoa. Clique para pôr no texto, na posição do cursor.
                A linha que só tem dado não preenchido não aparece no termo.
              </p>
              <div class="marcadores">
                <button v-for="m in editando.modelo.marcadores" :key="m.nome" type="button" :title="m.explicacao" :aria-label="`Pôr no texto: ${m.explicacao}`" @click="porMarcador(m.nome)">{{ `{${m.nome}\}` }}</button>
              </div>
            </template>
            <div v-else-if="editando.cor">
              <q-input v-model="form.valor" label="Nova cor *" maxlength="7" hint="Digite o código da cor ou clique no quadrado para escolher" outlined dense>
                <template #append>
                  <input v-model="form.valor" type="color" class="escolher-cor" aria-label="Escolher a cor" />
                </template>
              </q-input>
              <ul v-if="pares.length" class="pares" aria-label="Contraste com as outras cores do tema">
                <li v-for="p in pares" :key="p.nome">
                  <span class="pares__exemplo" :style="{ color: p.texto, background: p.fundo }">Exemplo 123</span>
                  <span class="col">Com “{{ p.nome }}”: contraste {{ umaCasa(p.valor) }} (mínimo {{ p.minimo.toLocaleString('pt-BR') }})</span>
                  <span v-if="!p.ok" class="texto-alerta"><q-icon name="sym_r_error" /> Difícil de ler</span>
                </li>
              </ul>
            </div>
            <q-list v-else role="radiogroup" aria-label="Regra">
              <q-item v-for="o in editando.opcoes" :key="o.valor" tag="label" class="q-px-none">
                <q-item-section avatar top><q-radio v-model="form.valor" :val="o.valor" :aria-label="o.nome" color="primary" /></q-item-section>
                <q-item-section>
                  <!-- cada tipo de fonte aparece na própria letra -->
                  <q-item-label :style="{ fontFamily: FAMILIAS[o.valor as NomeLetra] }">{{ o.nome }}</q-item-label>
                  <q-item-label class="texto-secundario">{{ o.explicacao }}</q-item-label>
                </q-item-section>
              </q-item>
            </q-list>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md q-pt-none">
            <q-input v-model="form.inicio" class="col-12 col-sm-6" type="date" label="Vale a partir de *" stack-label outlined dense :min="hoje" />
            <q-input v-model="form.motivo" class="col-12" type="textarea" rows="2" label="Motivo *" maxlength="500" outlined dense />
            <div v-if="erro" class="col-12"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></div>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="mudar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 620px; }
.dialogo.largo { max-width: 820px; }
.modelo summary { cursor: pointer; color: var(--grp-primario); }
.modelo__texto { white-space: pre-line; border: 1px solid var(--grp-borda); border-radius: 8px; padding: 12px; margin-top: 6px; font-weight: 400; }
.marcadores { display: flex; flex-wrap: wrap; gap: 6px; }
.marcadores button { font: inherit; font-size: 0.8rem; color: inherit; background: transparent; border: 1px solid var(--grp-borda); border-radius: 12px; padding: 2px 8px; cursor: pointer; }
.titulo-regra { font-size: 1rem; font-weight: 700; margin: 0; color: var(--grp-primario); }
:deep(.grupo) { border: 1px solid var(--grp-borda); border-radius: 8px; font-weight: 700; }
.amostra { display: inline-block; width: 1.1em; height: 1.1em; margin-right: 0.4rem; border: 1px solid var(--grp-texto-secundario); border-radius: 4px; vertical-align: -0.2em; }
.escolher-cor { width: 2.2rem; height: 1.8rem; padding: 0; border: 0; background: none; cursor: pointer; }
.pares { list-style: none; margin: 0.75rem 0 0; padding: 0; font-size: 0.85rem; }
.pares li { display: flex; align-items: center; gap: 0.75rem; padding: 0.2rem 0; }
.pares__exemplo { padding: 0.15rem 0.6rem; border: 1px solid var(--grp-borda); border-radius: 4px; font-weight: 600; }
.quebra { white-space: normal; overflow-wrap: anywhere; }
</style>
