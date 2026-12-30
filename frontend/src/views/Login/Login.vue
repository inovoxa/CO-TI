<template>
  <div
    :class="prefixCls"
    class="relative h-[100%] lt-md:px-10px lt-sm:px-10px lt-xl:px-10px lt-xl:px-10px"
  >
    <div class="relative mx-auto h-full flex">
      <div :class="`${prefixCls}__left relative flex-1 overflow-hidden lt-xl:hidden`">
        <!-- foto da instância (Sistema > Identidade visual) -->
        <img
          ref="fotoRef"
          :src="marca.fundoUrl"
          alt=""
          :class="[`${prefixCls}__foto`, { 'is-carregada': fotoCarregada }]"
          @load="fotoCarregada = true"
        />
        <div :class="`${prefixCls}__veu`"></div>
        <div class="relative h-full flex flex-col justify-between p-40px text-white">
          <div :class="`${prefixCls}__selo`">
            <img alt="" class="h-40px w-40px object-contain" :src="marca.logoUrl" />
            <span class="ml-12px text-18px font-bold">{{
              underlineToHump(appStore.getTitle)
            }}</span>
          </div>
          <Transition appear enter-active-class="animate__animated animate__fadeInUp">
            <div :class="`${prefixCls}__texto`">
              <h1 :class="`${prefixCls}__titulo`">{{ t('login.welcome') }}</h1>
              <!-- 1ª linha em destaque; as demais viram itens com marcador -->
              <p :class="`${prefixCls}__lead`">{{ frases[0] }}</p>
              <ul v-if="frases.length > 1" :class="`${prefixCls}__itens`">
                <li v-for="(f, i) in frases.slice(1)" :key="i">
                  <Icon
                    color="#5fd3a6"
                    icon="ep:circle-check-filled"
                    :size="18"
                    class="mt-1px shrink-0"
                  />
                  <span>{{ f }}</span>
                </li>
              </ul>
            </div>
          </Transition>
        </div>
      </div>
      <div
        class="relative flex-1 p-30px dark:bg-[var(--login-bg-color)] lt-sm:p-10px overflow-x-hidden overflow-y-auto"
      >
        <!-- 右上角的主题 -->
        <div
          class="flex items-center justify-between at-2xl:justify-end at-xl:justify-end"
          style="color: var(--el-text-color-primary)"
        >
          <div class="flex items-center at-2xl:hidden at-xl:hidden">
            <img alt="" class="mr-10px h-48px w-48px object-contain" :src="marca.logoUrl" />
            <span class="text-20px font-bold">{{ underlineToHump(appStore.getTitle) }}</span>
          </div>
          <div class="flex items-center justify-end space-x-10px h-48px">
          </div>
        </div>
        <!-- 右边的登录界面 -->
        <Transition appear enter-active-class="animate__animated animate__fadeIn">
          <div
            class="m-auto h-[calc(100%-60px)] w-[100%] flex items-center at-2xl:max-w-500px at-lg:max-w-500px at-md:max-w-500px at-xl:max-w-500px"
          >
            <!-- 账号登录 -->
            <LoginForm class="m-auto h-auto p-20px lt-xl:(rounded-3xl light:bg-white)" />
            <!-- 三方登录 -->
            <SSOLoginVue class="m-auto h-auto p-20px lt-xl:(rounded-3xl light:bg-white)" />
          </div>
        </Transition>
        <div class="absolute bottom-14px left-0 right-0 text-center">
          <InovoxaAssinatura />
        </div>
      </div>
    </div>
  </div>
</template>
<script lang="ts" setup>
import { underlineToHump } from '@/utils'

import { useDesign } from '@/hooks/web/useDesign'
import { useAppStore } from '@/store/modules/app'
import { useMarcaStore } from '@/store/modules/marca'
import InovoxaAssinatura from '@/components/Inovoxa/index.vue'

import { LoginForm, SSOLoginVue } from './components'

defineOptions({ name: 'Login' })

const { t } = useI18n()
const appStore = useAppStore()
const marca = useMarcaStore()
const { getPrefixCls } = useDesign()
const prefixCls = getPrefixCls('login')

/** A foto de fundo surge suavemente; se já estava no cache do navegador, aparece direto ao montar. */
const fotoRef = ref<HTMLImageElement>()
const fotoCarregada = ref(false)
onMounted(() => {
  // mesmo com a foto já no cache, deixa um quadro desfocado para a entrada aparecer
  if (fotoRef.value?.complete && fotoRef.value.naturalWidth) setTimeout(() => (fotoCarregada.value = true), 60)
})
watch(
  () => marca.fundoUrl,
  () => {
    fotoCarregada.value = false
    nextTick(() => {
      if (fotoRef.value?.complete && fotoRef.value.naturalWidth) fotoCarregada.value = true
    })
  }
)
const frases = computed(() =>
  marca.fraseLogin
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean)
)
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-login;

.#{$prefix-cls} {
  overflow: auto;

  &__foto {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
    opacity: 0;
    filter: blur(14px) saturate(0.6);
    transform-origin: 60% 40%;
    transition:
      opacity 2.2s ease-out,
      filter 2.8s ease-out;
    will-change: transform, opacity, filter;
    animation: login-foto 18s ease-in-out infinite alternate;

    /* surge aos poucos, saindo do desfocado, quando a foto termina de carregar */
    &.is-carregada {
      opacity: 1;
      filter: none;
    }
  }

  /* escurece embaixo para o texto ler bem sobre qualquer foto */
  &__veu {
    position: absolute;
    inset: 0;
    background:
      /* rodapé: sobe de baixo até passar do título, destacando as frases */
      linear-gradient(
        0deg,
        rgb(6 14 26 / 96%) 0%,
        rgb(6 14 26 / 88%) 22%,
        rgb(6 14 26 / 62%) 40%,
        rgb(6 14 26 / 20%) 55%,
        rgb(6 14 26 / 0%) 68%
      ),
      /* topo: leve sombra atrás do selo da logo */
      linear-gradient(180deg, rgb(6 14 26 / 40%) 0%, rgb(6 14 26 / 0%) 22%),
      linear-gradient(
        120deg,
        rgb(43 161 119 / 18%),
        rgb(58 111 176 / 12%) 50%,
        rgb(184 96 159 / 18%)
      );
  }

  &__selo {
    display: inline-flex;
    padding: 8px 16px 8px 8px;
    text-shadow: 0 1px 2px rgb(0 0 0 / 30%);
    background: rgb(255 255 255 / 14%);
    border: 1px solid rgb(255 255 255 / 22%);
    border-radius: 14px;
    backdrop-filter: blur(10px);
    align-items: center;
    align-self: flex-start;
  }

  &__texto {
    max-width: 540px;
    text-shadow: 0 1px 14px rgb(0 0 0 / 35%);
  }

  &__titulo {
    margin: 0;
    font-size: 46px;
    font-weight: 700;
    line-height: 1.1;
    letter-spacing: -0.02em;
  }

  &__lead {
    margin: 14px 0 0;
    font-size: 18px;
    font-weight: 500;
    line-height: 1.5;
    color: rgb(255 255 255 / 95%);
  }

  &__itens {
    display: flex;
    padding: 14px 18px;
    margin: 20px 0 0;
    list-style: none;
    background: rgb(255 255 255 / 8%);
    border: 1px solid rgb(255 255 255 / 14%);
    border-radius: 12px;
    backdrop-filter: blur(8px);
    flex-direction: column;
    gap: 8px;

    li {
      display: flex;
      font-size: 15px;
      line-height: 1.45;
      color: rgb(255 255 255 / 88%);
      gap: 10px;
      align-items: flex-start;
    }
  }
}

/* aproximação lenta com um leve deslize, indo e voltando */
@keyframes login-foto {
  from {
    transform: scale(1.04) translate3d(1.5%, 1%, 0);
  }

  to {
    transform: scale(1.22) translate3d(-4%, -3%, 0);
  }
}

@media (prefers-reduced-motion: reduce) {
  .#{$prefix-cls}__foto {
    transition: none;
    animation: none;
  }
}
</style>

<style lang="scss">
/* o formulário num cartão: separa do fundo e dá foco ao que a pessoa precisa preencher */
.login-form {
  width: 100%;
  max-width: 440px;
  padding: 32px 28px 12px !important;
  background: #fff;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 16px;
  box-shadow: 0 12px 32px rgb(15 23 42 / 8%);
}

.dark .login-form {
  background: rgb(255 255 255 / 4%);
  border-color: rgb(255 255 255 / 10%);
  box-shadow: 0 16px 40px rgb(0 0 0 / 25%);

  /* campos no tom do painel, em vez de preto sobre o azul */
  .el-input {
    --el-input-bg-color: rgb(255 255 255 / 6%);
    --el-input-border-color: rgb(255 255 255 / 14%);
    --el-input-hover-border-color: rgb(255 255 255 / 28%);
  }

  .el-input__wrapper {
    background-color: var(--el-input-bg-color);
  }

  .el-divider__text {
    background-color: var(--login-bg-color);
  }

  .el-card {
    background-color: var(--login-bg-color);
  }
}
</style>
