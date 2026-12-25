<script setup lang="ts">
import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { useQuasar } from 'quasar'
import { useRouter } from 'vue-router'
import { deleteJson } from '../../api/cliente'
import { useAdministradorGeral } from '../inicio/usuario'

/**
 * Exclui o contrato ou a despesa sem contrato inteiros. Só o Administrador Geral vê o botão; a pergunta com a
 * consequência e a justificativa vem da própria gravação (api/liberacao.ts).
 */
const props = defineProps<{ base: string; rotulo: string; lista: string }>()
const $q = useQuasar()
const router = useRouter()
const cliente = useQueryClient()
const geral = useAdministradorGeral()
const excluir = useMutation({ mutationFn: () => deleteJson(props.base) })

async function confirmar() {
  try {
    await excluir.mutateAsync()
  } catch (e) {
    $q.notify({ type: 'negative', message: (e as Error).message })
    return
  }
  // sai da página antes de atualizar as listas: o registro aberto não existe mais
  await router.push(props.lista)
  for (const chave of ['contratos', 'despesas', 'execucao']) cliente.invalidateQueries({ queryKey: [chave] })
}
</script>

<template>
  <q-btn v-if="geral" outline color="negative" icon="sym_r_delete" :label="rotulo" :loading="excluir.isPending.value" @click="confirmar" />
</template>
