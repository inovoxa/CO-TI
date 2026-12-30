<script lang="ts" setup>
import { usePermissionStore } from '@/store/modules/permission'
import { isUrl } from '@/utils/is'
import { pathResolve } from '@/utils/routerHelper'
import { createRouteLocation, resolveDynamicPath } from '@/utils/routeParams'

/** Caixa de pesquisa da barra lateral: acha qualquer tela que a pessoa pode abrir, pelo nome ou pela pasta. */
defineOptions({ name: 'MenuBusca' })

interface Tela {
  caminho: string
  titulo: string
  pasta: string
  icone?: string
  link?: string
  rota: AppRouteRecordRaw
  texto: string
}

const { t } = useI18n()
const router = useRouter()
const permissionStore = usePermissionStore()

const busca = ref('')
const aberta = ref(false)
const marcada = ref(0)
const caixa = ref<HTMLInputElement>()

/** Sem acento e em minúsculas: "Inventário" acha com "inventario". */
const simples = (s: string) =>
  s
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()

const titulo = (r: AppRouteRecordRaw) => (r.meta?.title ? t(r.meta.title as string) : '')

/** Só as telas que aparecem no menu (as folhas), com a pasta de onde vêm. */
const telas = computed<Tela[]>(() => {
  const lista: Tela[] = []
  const percorrer = (rotas: AppRouteRecordRaw[], pai: string, pastas: string[]) => {
    for (const r of rotas) {
      if (r.meta?.hidden) continue
      const caminho = isUrl(r.path) ? r.path : pathResolve(pai, r.path)
      const filhos = (r.children || []).filter((c) => !c.meta?.hidden)
      const nome = titulo(r)
      if (filhos.length) {
        percorrer(filhos, caminho, nome ? [...pastas, nome] : pastas)
      } else if (nome) {
        const pasta = pastas.join(' › ')
        lista.push({
          caminho: isUrl(caminho)
            ? caminho
            : resolveDynamicPath(caminho, r.meta?.params as Record<string, any>),
          titulo: nome,
          pasta,
          icone: r.meta?.icon as string | undefined,
          link: typeof r.meta?.link === 'string' ? (r.meta.link as string) : undefined,
          rota: r,
          texto: simples(`${nome} ${pasta}`)
        })
      }
    }
  }
  percorrer(permissionStore.getRouters, '/', [])
  return lista
})

/** Todas as palavras digitadas precisam aparecer; o nome da tela vale mais que o da pasta. */
const achadas = computed(() => {
  const palavras = simples(busca.value).split(/\s+/).filter(Boolean)
  if (!palavras.length) return []
  return telas.value
    .filter((x) => palavras.every((p) => x.texto.includes(p)))
    .map((x) => {
      const nome = simples(x.titulo)
      const peso = nome.startsWith(palavras[0]) ? 0 : palavras.every((p) => nome.includes(p)) ? 1 : 2
      return { x, peso }
    })
    .sort((a, b) => a.peso - b.peso || a.x.titulo.localeCompare(b.x.titulo, 'pt-BR'))
    .slice(0, 12)
    .map((a) => a.x)
})

watch(busca, () => {
  marcada.value = 0
  aberta.value = true
})

const limpar = () => {
  busca.value = ''
  aberta.value = false
}

const abrir = (tela?: Tela) => {
  if (!tela) return
  limpar()
  caixa.value?.blur()
  if (tela.link || isUrl(tela.caminho)) {
    window.open(tela.link || tela.caminho)
    return
  }
  router.push(createRouteLocation(tela.caminho, tela.rota.meta, tela.rota.name))
}

const teclar = (e: KeyboardEvent) => {
  const n = achadas.value.length
  if (e.key === 'ArrowDown' && n) {
    e.preventDefault()
    marcada.value = (marcada.value + 1) % n
  } else if (e.key === 'ArrowUp' && n) {
    e.preventDefault()
    marcada.value = (marcada.value - 1 + n) % n
  } else if (e.key === 'Enter') {
    abrir(achadas.value[marcada.value])
  } else if (e.key === 'Escape') {
    limpar()
    caixa.value?.blur()
  }
}

/** Ctrl+K em qualquer tela leva o cursor para a pesquisa. */
const atalho = (e: KeyboardEvent) => {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault()
    caixa.value?.focus()
  }
}
onMounted(() => window.addEventListener('keydown', atalho))
onBeforeUnmount(() => window.removeEventListener('keydown', atalho))

// fecha a lista um instante depois de sair da caixa, para o clique num resultado ainda valer
const sair = () => setTimeout(() => (aberta.value = false), 150)
</script>

<template>
  <div class="menu-busca">
    <div class="menu-busca__caixa">
      <Icon icon="ep:search" :size="14" class="menu-busca__lupa" />
      <input
        ref="caixa"
        v-model="busca"
        type="text"
        placeholder="Pesquisar no menu"
        aria-label="Pesquisar telas do menu"
        autocomplete="off"
        @focus="aberta = !!busca"
        @blur="sair"
        @keydown="teclar"
      />
      <span v-if="busca" class="menu-busca__limpar" title="Limpar" @mousedown.prevent="limpar">
        <Icon icon="ep:close" :size="12" />
      </span>
      <kbd v-else class="menu-busca__tecla" title="Atalho: Ctrl+K">Ctrl K</kbd>
    </div>
    <ul v-if="aberta && busca" class="menu-busca__lista" role="listbox">
      <li
        v-for="(x, i) in achadas"
        :key="x.caminho"
        role="option"
        :aria-selected="i === marcada"
        :class="{ 'is-marcada': i === marcada }"
        @mousedown.prevent="abrir(x)"
        @mouseenter="marcada = i"
      >
        <Icon v-if="x.icone" :icon="x.icone" :size="14" class="menu-busca__icone" />
        <div class="min-w-0">
          <div class="menu-busca__titulo">{{ x.titulo }}</div>
          <div v-if="x.pasta" class="menu-busca__pasta">{{ x.pasta }}</div>
        </div>
      </li>
      <li v-if="!achadas.length" class="menu-busca__nada">Nenhuma tela com “{{ busca }}”</li>
    </ul>
  </div>
</template>

<style lang="scss" scoped>
.menu-busca {
  position: relative;
  z-index: 10;
  /* a coluna da esquerda tem a largura do conteúdo: sem isto o input natural alargava a barra */
  /* 1px a menos: a risca da direita da coluna (layout-border__right, z-index 3) fica por baixo desta caixa */
  width: calc(var(--left-menu-max-width) - 1px);
  height: var(--menu-busca-height);
  padding: 6px 12px;
  background: var(--left-menu-bg-color);
  box-sizing: border-box;

  &__caixa {
    display: flex;
    align-items: center;
    gap: 6px;
    height: 32px;
    padding: 0 8px;
    border: 1px solid rgb(255 255 255 / 14%);
    border-radius: 6px;
    background: rgb(255 255 255 / 6%);
    transition: border-color 0.15s;

    &:focus-within {
      border-color: var(--el-color-primary);
    }

    input {
      flex: 1;
      width: 0;
      min-width: 0;
      border: none;
      outline: none;
      background: transparent;
      color: var(--left-menu-text-active-color);
      font-size: 13px;

      &::placeholder {
        color: var(--left-menu-text-color);
        opacity: 0.8;
      }
    }
  }

  &__lupa,
  &__limpar {
    color: var(--left-menu-text-color);
  }

  &__limpar {
    display: flex;
    cursor: pointer;

    &:hover {
      color: var(--left-menu-text-active-color);
    }
  }

  &__tecla {
    padding: 0 4px;
    border: 1px solid rgb(255 255 255 / 16%);
    border-radius: 4px;
    color: var(--left-menu-text-color);
    font-family: inherit;
    font-size: 10px;
    line-height: 16px;
    white-space: nowrap;
  }

  &__lista {
    position: absolute;
    top: calc(100% - 2px);
    left: 12px;
    right: 12px;
    max-height: 60vh;
    margin: 0;
    padding: 4px;
    overflow-y: auto;
    list-style: none;
    border: 1px solid rgb(255 255 255 / 12%);
    border-radius: 6px;
    background: var(--left-menu-bg-color);
    box-shadow: 0 8px 24px rgb(0 0 0 / 40%);

    li {
      display: flex;
      align-items: center;
      gap: 8px;
      padding: 6px 8px;
      border-radius: 4px;
      cursor: pointer;
      color: var(--left-menu-text-color);

      &.is-marcada {
        background: var(--left-menu-bg-active-color);
        color: var(--left-menu-text-active-color);

        .menu-busca__pasta {
          color: inherit;
          opacity: 0.8;
        }
      }
    }
  }

  &__icone {
    flex: none;
  }

  &__titulo {
    overflow: hidden;
    font-size: 13px;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__pasta {
    overflow: hidden;
    font-size: 11px;
    opacity: 0.7;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .menu-busca__lista &__nada,
  &__nada {
    cursor: default;
    font-size: 12px;
  }
}
</style>
