<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { type QualPasta, useEscolherPasta, usePastas } from './copias'

/** Escolha da pasta da cópia, navegando pelas pastas do computador em que o GRP roda. */
const props = defineProps<{ qual: QualPasta; atual: string | null }>()
const emit = defineEmits<{ fechar: [salvou: boolean] }>()

const aberta = ref<string | null>(null)
const conteudo = usePastas(aberta)
const escolher = useEscolherPasta()
const pasta = ref(props.atual ?? '')
const erro = ref<string | null>(null)
const titulo = computed(() => (props.qual === 'PRINCIPAL' ? 'Onde gravar a cópia' : 'Onde gravar a segunda cópia'))
watch(aberta, (c) => {
  if (c) pasta.value = c
  erro.value = null
})

async function salvar(valor: string | null) {
  if (valor !== null && !valor.trim()) {
    erro.value = 'Escolha uma pasta.'
    return
  }
  try {
    await escolher.mutateAsync({ qual: props.qual, pasta: valor?.trim() ?? null })
    emit('fechar', true)
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}
</script>

<template>
  <q-card class="dialogo" role="dialog" aria-labelledby="titulo-pasta">
    <q-form novalidate @submit.prevent="salvar(pasta)">
      <q-card-section>
        <h2 id="titulo-pasta" class="titulo-dialogo">{{ titulo }}</h2>
        <p class="texto-secundario q-mb-none">Clique em um disco ou pasta para abrir. Quando chegar à pasta desejada, clique em “Gravar aqui”.</p>
      </q-card-section>
      <q-card-section class="q-pt-none">
        <q-list bordered dense class="pastas" aria-label="Pastas">
          <q-item v-if="aberta" v-ripple clickable @click="aberta = conteudo.data.value?.acima ?? null">
            <q-item-section avatar><q-icon name="sym_r_arrow_upward" class="icone-interface" /></q-item-section>
            <q-item-section>Voltar</q-item-section>
          </q-item>
          <q-item v-for="p in conteudo.data.value?.pastas ?? []" :key="p.caminho" v-ripple clickable @click="aberta = p.caminho">
            <q-item-section avatar><q-icon :name="aberta ? 'sym_r_folder' : 'sym_r_hard_drive'" class="icone-interface" /></q-item-section>
            <q-item-section>{{ p.nome }}</q-item-section>
          </q-item>
          <q-item v-if="conteudo.isPending.value"><q-item-section class="texto-secundario">Carregando…</q-item-section></q-item>
          <q-item v-else-if="conteudo.error.value"><q-item-section class="texto-alerta">{{ conteudo.error.value.message }}</q-item-section></q-item>
          <q-item v-else-if="!conteudo.data.value?.pastas.length"><q-item-section class="texto-secundario">Não há outras pastas aqui.</q-item-section></q-item>
        </q-list>
        <q-input v-model="pasta" class="q-mt-md" label="Pasta escolhida *" maxlength="250" hint="Para criar uma pasta nova, escreva o nome dela no fim" outlined dense />
        <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p>
      </q-card-section>
      <q-card-actions align="right" class="q-pa-md">
        <q-btn v-if="qual === 'SEGUNDA' && atual" flat no-caps color="primary" label="Não usar segunda cópia" @click="salvar(null)" />
        <q-btn v-if="qual === 'PRINCIPAL'" flat no-caps color="primary" label="Usar a pasta da instalação" @click="salvar(null)" />
        <q-space />
        <q-btn outline color="primary" label="Cancelar" @click="emit('fechar', false)" />
        <q-btn type="submit" unelevated color="primary" label="Gravar aqui" :loading="escolher.isPending.value" />
      </q-card-actions>
    </q-form>
  </q-card>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 620px; }
.pastas { max-height: 280px; overflow-y: auto; border-radius: 6px; }
</style>
