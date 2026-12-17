<template>
  <el-form
    ref="formRef"
    :model="valores"
    :rules="regras"
    label-position="top"
    :disabled="desabilitado"
  >
    <template v-for="(s, i) in secoesVisiveis" :key="i">
      <div v-if="secoesVisiveis.length > 1 || s.nome" class="secao">{{ s.nome }}</div>
      <el-row :gutter="16">
        <template v-for="p in s.perguntas" :key="p.name">
          <el-col :md="larga(p) ? 24 : 12" :span="24">
            <el-form-item :label="p.label" :prop="p.name">
              <el-input
                v-if="p.type === 'textarea'"
                v-model="valores[p.name]"
                :autosize="{ minRows: 3, maxRows: 8 }"
                maxlength="10000"
                type="textarea"
              />
              <el-select
                v-else-if="p.type === 'select'"
                v-model="valores[p.name]"
                class="w-full"
                clearable
                filterable
              >
                <el-option v-for="v in p.values" :key="v" :label="v" :value="v" />
              </el-select>
              <el-checkbox-group
                v-else-if="p.type === 'multipla' && (p.values || []).length <= 8"
                v-model="valores[p.name]"
              >
                <el-checkbox v-for="v in p.values" :key="v" :label="v" :value="v" />
              </el-checkbox-group>
              <el-select
                v-else-if="p.type === 'multipla'"
                v-model="valores[p.name]"
                class="w-full"
                clearable
                collapse-tags
                collapse-tags-tooltip
                filterable
                :max-collapse-tags="5"
                multiple
              >
                <el-option v-for="v in p.values" :key="v" :label="v" :value="v" />
              </el-select>
              <el-radio-group v-else-if="p.type === 'radios'" v-model="valores[p.name]">
                <el-radio v-for="v in p.values" :key="v" :value="v">{{ v }}</el-radio>
              </el-radio-group>
              <LoginRedeSelect v-else-if="p.type === 'usuario'" v-model="valores[p.name]" />
              <AprovadorSelect v-else-if="p.type === 'aprovador'" v-model="valores[p.name]" />
              <SistemaSelect v-else-if="p.type === 'sistema'" v-model="valores[p.name]" />
              <OcupacaoSelect v-else-if="p.type === 'ocupacao'" v-model="valores[p.name]" />
              <UnidadeNomeSelect v-else-if="p.type === 'location'" v-model="valores[p.name]" />
              <el-date-picker
                v-else-if="p.type === 'date'"
                v-model="valores[p.name]"
                class="!w-full"
                format="DD/MM/YYYY"
                placeholder="dd/mm/aaaa"
                type="date"
                value-format="DD/MM/YYYY"
              />
              <el-input
                v-else
                v-model="valores[p.name]"
                :inputmode="
                  p.type === 'number'
                    ? 'decimal'
                    : p.type === 'cpf' || p.type === 'cns'
                      ? 'numeric'
                      : p.type === 'email'
                        ? 'email'
                        : undefined
                "
                :placeholder="
                  p.type === 'cpf'
                    ? '000.000.000-00'
                    : p.type === 'cns'
                      ? '000 0000 0000 0000'
                      : undefined
                "
                :maxlength="p.type === 'cpf' ? 14 : p.type === 'cns' ? 18 : 500"
              />
              <div v-if="p.ajuda" class="ajuda">{{ p.ajuda }}</div>
            </el-form-item>
          </el-col>
          <el-col v-if="confirma(p)" :md="12" :span="24">
            <el-form-item :label="`Confirme: ${p.label}`" :prop="confirmacao(p)">
              <el-input
                v-model="valores[confirmacao(p)]"
                autocomplete="off"
                inputmode="email"
                maxlength="500"
                @paste.prevent
              />
              <div class="ajuda">Digite de novo, sem colar, para evitar erro de digitação.</div>
            </el-form-item>
          </el-col>
        </template>
      </el-row>
    </template>
  </el-form>
</template>

<script lang="ts" setup>
import type { FormItemRule } from 'element-plus'
import type { Definicao, Pergunta } from '@/api/itsm'
import AprovadorSelect from './AprovadorSelect.vue'
import LoginRedeSelect from './LoginRedeSelect.vue'
import SistemaSelect from './SistemaSelect.vue'
import OcupacaoSelect from './OcupacaoSelect.vue'
import UnidadeNomeSelect from './UnidadeNomeSelect.vue'
import { marcadores, ocupacoes, sistemas } from './listasDoFormulario'

/** Desenha e valida um formulário do catálogo (a validação final é do servidor). */
const props = defineProps<{ definicao: Definicao; desabilitado?: boolean }>()
const valores = defineModel<Record<string, any>>({ required: true })
const formRef = ref()

const EMAIL = /^[^@\s]{1,64}@[^@\s]{1,190}\.[^@\s]{2,}$/
const NUMERO = /^-?\d{1,15}([.,]\d{1,6})?$/

/** "/^[0-9]{11}$/i" (estilo JavaScript, como no formularios_definicoes.json) ou a expressão pura. */
const expressao = (r?: string): RegExp | null => {
  if (!r) return null
  try {
    const m = r.trim().match(/^\/(.*)\/([a-z]*)$/s)
    return m ? new RegExp(m[1], m[2].includes('i') ? 'iu' : 'u') : new RegExp(r, 'u')
  } catch {
    return null
  }
}

/** Dígitos verificadores do CPF, a mesma conta do servidor (aceita pontuação). */
const cpfValido = (v: string) => {
  const c = v.replace(/[\s.\-/]/g, '')
  if (!/^\d{11}$/.test(c) || /^(\d)\1{10}$/.test(c)) return false
  for (const dv of [9, 10]) {
    let soma = 0
    for (let i = 0; i < dv; i++) soma += Number(c[i]) * (dv + 1 - i)
    if (((soma * 10) % 11) % 10 !== Number(c[dv])) return false
  }
  return true
}

/** Cartão Nacional de Saúde, a mesma conta do servidor (aceita espaços). */
const cnsValido = (v: string) => {
  const c = v.replace(/[\s.\-/]/g, '')
  if (!/^\d{15}$/.test(c)) return false
  const d = (i: number) => Number(c[i])
  if (c[0] === '1' || c[0] === '2') {
    let soma = 0
    for (let i = 0; i < 11; i++) soma += d(i) * (15 - i)
    let dv = 11 - (soma % 11)
    if (dv === 11) dv = 0
    if (dv === 10) {
      soma += 2
      dv = 11 - (soma % 11)
      return c === c.slice(0, 11) + '001' + dv
    }
    return c === c.slice(0, 11) + '000' + dv
  }
  if ('789'.includes(c[0])) {
    let soma = 0
    for (let i = 0; i < 15; i++) soma += d(i) * (15 - i)
    return soma % 11 === 0
  }
  return false
}

/** E-mail digitado duas vezes; a segunda resposta vai junto, mas o servidor descarta o que não é pergunta. */
const confirma = (p: Pergunta) => p.type === 'email' && !!p.confirmar
const confirmacao = (p: Pergunta) => `${p.name}__confirmacao`

const larga = (p: Pergunta) =>
  p.type === 'textarea' || p.type === 'radios' || p.type === 'multipla' || p.label.length > 60

/**
 * Mesma regra do servidor: a resposta de uma pergunta oculta não conta, e o que depende dela também some. A resposta
 * de uma pergunta de cadastro casa também pelos marcadores da opção (ex.: sistema da Saúde → "dados_saude").
 */
const secoesVisiveis = computed(() => {
  const respondidas: Record<string, string[]> = {}
  return props.definicao.secoes
    .map((s) => ({
      ...s,
      perguntas: s.perguntas.filter((p) => {
        const ok = (p.visivelSe || []).every((c) =>
          (respondidas[c.campo] || []).some((r) => c.valores.includes(r))
        )
        if (ok) {
          const v = valores.value[p.name]
          const lista: string[] = Array.isArray(v) ? v : v ? [String(v)] : []
          respondidas[p.name] =
            v && !Array.isArray(v) ? [...lista, ...marcadores(p.type, String(v))] : lista
        }
        return ok
      })
    }))
    .filter((s) => s.perguntas.length > 0)
})

const regras = computed(() => {
  const r: Record<string, FormItemRule[]> = {}
  for (const s of props.definicao.secoes) {
    for (const p of s.perguntas) {
      const lista: FormItemRule[] = []
      if (p.required) {
        lista.push({
          required: true,
          message: 'Obrigatório',
          ...(p.type === 'multipla' ? { type: 'array' as const } : {}),
          trigger:
            p.type === 'select' ||
            p.type === 'radios' ||
            p.type === 'date' ||
            p.type === 'usuario' ||
            p.type === 'aprovador' ||
            p.type === 'sistema' ||
            p.type === 'ocupacao' ||
            p.type === 'location' ||
            p.type === 'multipla'
              ? 'change'
              : 'blur'
        })
      }
      const formato =
        p.type === 'email'
          ? EMAIL
          : p.type === 'number'
            ? NUMERO
            : p.type === 'regex'
              ? expressao(p.regex)
              : null
      if (p.type === 'cpf') {
        lista.push({
          trigger: 'blur',
          validator: (_r, v, cb) =>
            !v || cpfValido(String(v)) ? cb() : cb(new Error('CPF inválido'))
        })
      }
      if (p.type === 'cns') {
        lista.push({
          trigger: 'blur',
          validator: (_r, v, cb) =>
            !v || cnsValido(String(v)) ? cb() : cb(new Error('CNS inválido'))
        })
      }
      if (confirma(p)) {
        r[confirmacao(p)] = [
          {
            trigger: 'blur',
            validator: (_r, v, cb) => {
              const original = String(valores.value[p.name] || '')
                .trim()
                .toLowerCase()
              const repetido = String(v || '')
                .trim()
                .toLowerCase()
              if (!original && !repetido) return cb()
              if (!repetido) return cb(new Error('Digite o e-mail de novo'))
              return repetido === original ? cb() : cb(new Error('Os dois e-mails não são iguais'))
            }
          }
        ]
      }
      if (formato) {
        lista.push({
          trigger: 'blur',
          validator: (_r, v, cb) =>
            !v || formato.test(String(v).trim())
              ? cb()
              : cb(
                  new Error(
                    p.type === 'email'
                      ? 'E-mail inválido'
                      : p.type === 'number'
                        ? 'Número inválido'
                        : 'Formato inválido'
                  )
                )
        })
      }
      r[p.name] = lista
    }
  }
  return r
})

// as condições dependem das listas (o que cada sistema e ocupação marca): carrega já, mesmo antes de abrir o campo
onMounted(() => {
  const tipos = new Set(props.definicao.secoes.flatMap((s) => s.perguntas.map((p) => p.type)))
  if (tipos.has('sistema')) sistemas.carregar().catch(() => {})
  if (tipos.has('ocupacao')) ocupacoes.carregar().catch(() => {})
})

const validar = async (): Promise<boolean> =>
  (await formRef.value?.validate().catch(() => false)) === true
const limpar = () => formRef.value?.clearValidate()

defineExpose({ validar, limpar })
</script>

<style scoped>
.ajuda {
  width: 100%;
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}

.secao {
  margin: 4px 0 12px;
  padding-bottom: 6px;
  font-weight: 600;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
</style>
