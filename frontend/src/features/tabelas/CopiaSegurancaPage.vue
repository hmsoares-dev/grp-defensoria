<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed } from 'vue'
import { ErroApi } from '../../api/cliente'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { type Copia, tamanhoLegivel, useCopias, useFazerCopia } from './copias'

/** Cópia de segurança do banco: situação, cópias feitas e pedido de uma cópia agora. */
const $q = useQuasar()
const consulta = useCopias()
const fazer = useFazerCopia()
const situacao = computed(() => consulta.data.value)
const ultimaBoa = computed(() => situacao.value?.copias.find((c) => !c.erro) ?? null)

const dataHora = (iso: string) => new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

function resultado(c: Copia): { texto: string; alerta: boolean } {
  if (c.erro) return { texto: 'Falhou', alerta: true }
  if (c.apagadaEm) return { texto: 'Apagada depois do prazo', alerta: false }
  if (!c.disponivel) return { texto: 'Arquivo não encontrado', alerta: true }
  if (c.erroSegunda) return { texto: 'Feita, sem a segunda pasta', alerta: true }
  return { texto: 'Feita e conferida', alerta: false }
}

async function fazerAgora() {
  try {
    const c = await fazer.mutateAsync()
    if (c.erro) $q.notify({ type: 'negative', message: 'A cópia falhou. Veja o motivo na lista.' })
    else if (c.erroSegunda) $q.notify({ type: 'negative', message: 'Cópia feita, mas não foi para a segunda pasta.' })
    else $q.notify({ message: 'Cópia feita e conferida.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2500 })
  } catch (e) {
    $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível fazer a cópia.' })
  }
}

const colunas = colunasOrdenaveis([
  { name: 'iniciadaEm', label: 'Data e hora', field: 'iniciadaEm', align: 'left' as const },
  { name: 'resultado', label: 'Resultado', field: (c: Copia) => resultado(c).texto, align: 'left' as const },
  { name: 'origem', label: 'Pedida por', field: (c: Copia) => (c.automatica ? 'Automática' : c.solicitadaPor), align: 'left' as const },
  { name: 'tamanho', label: 'Tamanho', field: (c: Copia) => c.tamanho ?? 0, align: 'right' as const },
  { name: 'arquivo', label: 'Arquivo ou motivo da falha', field: (c: Copia) => c.erro ?? c.arquivo, align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">Cópia de segurança</h1>
      </div>
      <q-btn
        v-if="situacao?.ativa"
        unelevated
        color="primary"
        icon="sym_r_backup"
        label="Fazer cópia agora"
        :loading="fazer.isPending.value"
        @click="fazerAgora"
      />
    </header>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar as cópias.</p>
    <p v-else-if="situacao && !situacao.ativa" class="aviso"><q-icon name="sym_r_info" />Neste servidor, a cópia não é feita pelo GRP. Ela deve ser feita pelo serviço de banco de dados.</p>

    <template v-else-if="situacao">
      <p v-for="a in situacao.avisos" :key="a" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ a }}</p>
      <p v-if="!situacao.avisos.length && ultimaBoa" class="aviso"><q-icon name="sym_r_check_circle" />Tudo certo. Última cópia: {{ dataHora(ultimaBoa.iniciadaEm) }}.</p>

      <q-card flat bordered>
        <q-card-section>
          <dl class="dados">
            <dt>Quando</dt>
            <dd>{{ situacao.automatica ? `Todo dia, às ${situacao.horario}h. Se o GRP estiver desligado, a cópia é feita quando ele for ligado.` : 'Só quando o Administrador pede.' }}</dd>
            <dt>Pasta</dt>
            <dd>{{ situacao.pasta }}</dd>
            <dt>Segunda pasta</dt>
            <dd>{{ situacao.segundaPasta ?? 'Nenhuma' }}</dd>
          </dl>
          <q-btn to="/tabelas/regras-sistema" flat dense no-caps color="primary" icon="sym_r_rule_settings" label="Mudar em Regras do sistema" />
        </q-card-section>
      </q-card>
      <p class="texto-secundario q-mb-none">
        O arquivo contém todos os dados do GRP e não tem senha: guarde as pastas com cuidado. Para recuperar os dados de
        uma cópia, use “recuperar-copia.cmd”, na pasta do projeto.
      </p>

      <p v-if="!situacao.copias.length" class="texto-secundario">Nenhuma cópia ainda.</p>
      <q-table v-else class="tabela-grp" flat bordered dense :rows="situacao.copias" :columns="colunas" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
        <template #body="{ row: c }: { row: Copia }">
          <q-tr>
            <q-td class="text-no-wrap">{{ dataHora(c.iniciadaEm) }}</q-td>
            <q-td :class="{ 'texto-alerta': resultado(c).alerta }">{{ resultado(c).texto }}</q-td>
            <q-td>{{ c.automatica ? 'Automática' : c.solicitadaPor }}</q-td>
            <q-td class="text-right text-no-wrap">{{ tamanhoLegivel(c.tamanho) }}</q-td>
            <q-td class="quebra">
              {{ c.erro ?? c.arquivo }}
              <div v-if="c.segundoArquivo" class="texto-secundario">{{ c.segundoArquivo }}</div>
              <div v-if="c.erroSegunda" class="texto-alerta">Segunda pasta: {{ c.erroSegunda }}</div>
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>
  </section>
</template>

<style scoped>
.dados { display: grid; grid-template-columns: max-content 1fr; gap: 0.35rem 1rem; margin: 0 0 0.5rem; }
.dados dt { font-weight: 600; }
.dados dd { margin: 0; overflow-wrap: anywhere; }
.quebra { white-space: normal; overflow-wrap: anywhere; }
</style>
