<script setup lang="ts">
import { useLocale } from '../composables/useLocale';
const { t } = useLocale();
</script>

<template>
  <section class="card">
    <h1>404</h1>
    <p>{{ t('페이지를 찾을 수 없습니다.') }}</p>
    <a href="#/board" class="btn btn-primary">{{ t('홈으로') }}</a>
  </section>
</template>
