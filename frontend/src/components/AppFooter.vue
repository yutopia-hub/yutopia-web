<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue';

import { getLang, t } from '../i18n/i18n.js';

const locale = ref(getLang());
const syncLanguage = () => (locale.value = getLang());

onMounted(() => window.addEventListener('langchange', syncLanguage));
onBeforeUnmount(() => window.removeEventListener('langchange', syncLanguage));
</script>

<template>
  <footer id="app-footer">
    <div class="footer-inner">
      <p :key="locale">{{ t('© 2026 윷토피아 YUTOPIA · SSAFY 팀 프로젝트') }}</p>
    </div>
  </footer>
</template>
