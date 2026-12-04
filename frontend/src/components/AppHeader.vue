<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';

import { logoutRequest } from '../api/authApi.js';
import logo from '../assets/images/logo.png';
import { getLang, setLang, t } from '../i18n/i18n.js';
import { authStore, logout } from '../store/authStore.js';
import { getTheme, toggleTheme } from '../utils/theme.js';
import AppNavLink from './AppNavLink.vue';
import '../styles/header.css';

interface AuthUser {
  nickname?: string;
}

interface AuthState {
  user: AuthUser | null;
  token: string | null;
}

interface NavigationItem {
  href: string;
  label: string;
  icon: 'yut' | 'map' | 'luggage';
}

const props = defineProps<{
  currentPath: string;
}>();

const auth = ref<AuthState>(authStore.getState() as AuthState);
const locale = ref(getLang());
const theme = ref(getTheme());
const pending = ref(false);
const errorMessage = ref('');

const navigation = computed<NavigationItem[]>(() => {
  locale.value;
  return [
    { href: '/board', label: t('윷 던지기'), icon: 'yut' },
    { href: '/map', label: t('여행지 찾기'), icon: 'map' },
    { href: '/mypage', label: t('나의 여행'), icon: 'luggage' },
  ];
});

const isMyPage = computed(() => props.currentPath.startsWith('/mypage'));
const userLabel = computed(() => t('{name}님', { name: auth.value.user?.nickname ?? '' }));

const isActive = (href: string) =>
  props.currentPath === href || props.currentPath.startsWith(`${href}/`);

const switchLanguage = () => setLang(locale.value === 'ko' ? 'en' : 'ko');
const switchTheme = () => toggleTheme();

const handleLogout = async () => {
  if (pending.value) return;
  pending.value = true;
  errorMessage.value = '';
  try {
    await logoutRequest();
    logout();
    window.location.hash = '/board';
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : t('로그아웃하지 못했어요.');
  } finally {
    pending.value = false;
  }
};

let unsubscribeAuth: (() => void) | undefined;
const syncLanguage = () => (locale.value = getLang());
const syncTheme = () => (theme.value = getTheme());

onMounted(() => {
  unsubscribeAuth = authStore.subscribe((state: AuthState) => (auth.value = state));
  window.addEventListener('langchange', syncLanguage);
  window.addEventListener('themechange', syncTheme);
});

onBeforeUnmount(() => {
  unsubscribeAuth?.();
  window.removeEventListener('langchange', syncLanguage);
  window.removeEventListener('themechange', syncTheme);
});
</script>

<template>
  <header id="app-header">
    <nav class="nav" :aria-label="t('주 메뉴')">
      <div class="nav-links">
        <AppNavLink href="/board" label="YUTOPIA" :active="isActive('/board')" brand>
          <img :src="logo" :alt="t('윷토피아')" class="nav-logo" />
        </AppNavLink>

        <AppNavLink
          v-for="item in navigation"
          :key="item.href"
          :href="item.href"
          :label="item.label"
          :active="isActive(item.href)"
        >
          <span class="nav-icon" aria-hidden="true">
            <svg v-if="item.icon === 'yut'" viewBox="0 0 24 24" fill="none" stroke="currentColor">
              <rect x="5" y="3" width="5" height="18" rx="2.5" transform="rotate(-18 7.5 12)" />
              <rect x="14" y="3" width="5" height="18" rx="2.5" transform="rotate(18 16.5 12)" />
            </svg>
            <svg
              v-else-if="item.icon === 'map'"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
            >
              <path d="m3 6 6-3 6 3 6-3v15l-6 3-6-3-6 3V6Z" />
              <path d="M9 3v15m6-12v15" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor">
              <rect x="5" y="6" width="14" height="14" rx="3" />
              <path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M9 10v6m6-6v6" />
            </svg>
          </span>
        </AppNavLink>
      </div>

      <div class="nav-side">
        <div class="nav-auth">
          <template v-if="auth.user && auth.token">
            <span class="nav-user">
              <span class="nav-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor">
                  <circle cx="12" cy="8" r="4" />
                  <path d="M4 21v-2a8 8 0 0 1 16 0v2" />
                </svg>
              </span>
              <span class="nav-user-name" :title="userLabel">{{ userLabel }}</span>
            </span>
            <button type="button" class="btn" :disabled="pending" @click="handleLogout">
              {{ t('로그아웃') }}
            </button>
          </template>
          <template v-else-if="!isMyPage">
            <a href="#/login">{{ t('로그인') }}</a>
            <a href="#/signup">{{ t('회원가입') }}</a>
          </template>
        </div>

        <div class="nav-prefs">
          <button
            type="button"
            class="nav-pref"
            :aria-label="locale === 'ko' ? 'Switch to English' : '한국어로 전환'"
            @click="switchLanguage"
          >
            {{ locale === 'ko' ? 'EN' : '한' }}
          </button>
          <button
            type="button"
            class="nav-pref"
            :aria-label="t(theme === 'dark' ? '라이트 모드로 전환' : '다크 모드로 전환')"
            @click="switchTheme"
          >
            <svg
              v-if="theme === 'dark'"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              aria-hidden="true"
            >
              <circle cx="12" cy="12" r="4" />
              <path d="M12 2v2m0 16v2M4.9 4.9l1.4 1.4m11.4 11.4 1.4 1.4M2 12h2m16 0h2" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true">
              <path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8Z" />
            </svg>
          </button>
        </div>
      </div>
    </nav>
    <p v-if="errorMessage" id="header-error" class="error" role="alert">{{ errorMessage }}</p>
  </header>
</template>

<style scoped>
svg {
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>
