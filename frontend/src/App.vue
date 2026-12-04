<script setup lang="ts">
import { computed } from 'vue';

import AppFooter from './components/AppFooter.vue';
import AppHeader from './components/AppHeader.vue';
import { useHashRoute } from './composables/useHashRoute';
import BoardPage from './pages/BoardPage.vue';
import ForgotPasswordPage from './pages/ForgotPasswordPage.vue';
import LoginPage from './pages/LoginPage.vue';
import MapPage from './pages/MapPage.vue';
import MemberEditPage from './pages/MemberEditPage.vue';
import MyPage from './pages/MyPage.vue';
import NotFoundPage from './pages/NotFoundPage.vue';
import PlaceDetailPage from './pages/PlaceDetailPage.vue';
import SignupPage from './pages/SignupPage.vue';

const route = useHashRoute();
const pages = {
  board: BoardPage,
  map: MapPage,
  'place-detail': PlaceDetailPage,
  mypage: MyPage,
  'member-edit': MemberEditPage,
  login: LoginPage,
  signup: SignupPage,
  'forgot-password': ForgotPasswordPage,
  'not-found': NotFoundPage,
};
const currentPage = computed(() => pages[route.value.name]);
const pageProps = computed(() => ({ ...route.value.query, ...route.value.params }));
</script>

<template>
  <div id="app-shell">
    <AppHeader :current-path="route.path" />
    <main id="app-root">
      <component :is="currentPage" :key="route.fullPath" v-bind="pageProps" />
    </main>
    <AppFooter />
  </div>
</template>
