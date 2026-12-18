<script lang="ts" setup>
import { computed, onMounted, ref, unref, watch } from 'vue'
import { useAppStore } from '@/store/modules/app'
import { useMarcaStore } from '@/store/modules/marca'
import { useDesign } from '@/hooks/web/useDesign'
import { getLayoutRenderMode, isHeaderNavLayout } from '@/utils/layout'

defineOptions({ name: 'Logo' })

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('logo')

const appStore = useAppStore()
const marca = useMarcaStore()

const show = ref(true)

const title = computed(() => appStore.getTitle)
/** Nome longo (ex.: Centro de Tecnologia da Informação) vai em duas linhas, com letra menor. */
const longo = computed(() => (title.value || '').length > 18)

const layout = computed(() => appStore.getLayout)

const collapse = computed(() => appStore.getCollapse)

onMounted(() => {
  if (unref(collapse)) show.value = false
})

watch(
  () => collapse.value,
  (collapse: boolean) => {
    if (
      getLayoutRenderMode(unref(layout)) === 'topLeft' ||
      getLayoutRenderMode(unref(layout)) === 'cutMenu'
    ) {
      show.value = true
      return
    }
    if (!collapse) {
      setTimeout(() => {
        show.value = !collapse
      }, 400)
    } else {
      show.value = !collapse
    }
  }
)

watch(
  () => layout.value,
  (layout) => {
    const renderMode = getLayoutRenderMode(layout)
    if (renderMode === 'top' || renderMode === 'cutMenu') {
      show.value = true
    } else {
      if (unref(collapse)) {
        show.value = false
      } else {
        show.value = true
      }
    }
  }
)
</script>

<template>
  <div>
    <router-link
      :class="[
        prefixCls,
        getLayoutRenderMode(layout) !== 'classic' ? `${prefixCls}__Top` : '',
        'flex !h-[var(--logo-height)] items-center cursor-pointer pl-8px relative decoration-none overflow-hidden'
      ]"
      to="/"
    >
      <img
        :src="marca.logoUrl"
        alt=""
        class="h-[calc(var(--logo-height)-14px)] w-[calc(var(--logo-height)-14px)] shrink-0 object-contain"
      />
      <div
        v-if="show"
        :class="[
          'titulo ml-10px',
          longo ? 'titulo--longo' : 'text-16px font-700',
          {
            'text-[var(--logo-title-text-color)]': getLayoutRenderMode(layout) === 'classic',
            'text-[var(--top-header-text-color)]':
              getLayoutRenderMode(layout) === 'topLeft' ||
              isHeaderNavLayout(layout) ||
              getLayoutRenderMode(layout) === 'cutMenu'
          }
        ]"
      >
        {{ title }}
      </div>
    </router-link>
  </div>
</template>

<style scoped>
.titulo {
  min-width: 0;
  padding-right: 10px;
  font-family: 'Segoe UI', Inter, Roboto, 'Helvetica Neue', Arial, sans-serif;
  letter-spacing: 0.1px;
}

.titulo--longo {
  display: -webkit-box;
  overflow: hidden;
  font-size: 13px;
  font-weight: 600;
  line-height: 1.25;
  letter-spacing: 0.2px;
  opacity: 0.95;
  -webkit-box-orient: vertical;
  text-wrap: balance;
  -webkit-line-clamp: 2;
}
</style>
