<script setup lang="ts">
import type { AvisoConsulta } from './preenchimento'

/** Resultado da consulta de CNPJ ou CEP, dentro da linha do formulário. */
defineProps<{ aviso: AvisoConsulta | null }>()
</script>

<template>
  <div v-if="aviso" class="col-12">
    <p :role="aviso.tipo === 'alerta' ? 'alert' : 'status'" class="aviso q-my-none" :class="{ 'aviso--alerta': aviso.tipo === 'alerta' }">
      <q-icon :name="aviso.tipo === 'ok' ? 'sym_r_check_circle' : aviso.tipo === 'alerta' ? 'sym_r_warning' : 'sym_r_info'" />{{ aviso.texto }}
    </p>
  </div>
</template>
