<script setup lang="ts">
import { onMounted, ref } from 'vue';

import { getMyProfile, updateMyProfile } from '../api/memberApi.js';
import { useLocale } from '../composables/useLocale';
import { isAuthenticated, updateUser } from '../store/authStore.js';

const { t } = useLocale();
const email = ref('');
const nickname = ref('');
const loading = ref(true);
const pending = ref(false);
const errorMessage = ref('');

onMounted(async () => {
  if (!isAuthenticated()) {
    window.location.hash = '/login';
    return;
  }
  try {
    const user = await getMyProfile();
    email.value = user.email;
    nickname.value = user.nickname;
  } catch (error) {
    errorMessage.value =
      error instanceof Error ? error.message : '회원 정보를 불러오지 못했습니다.';
  } finally {
    loading.value = false;
  }
});

const submit = async () => {
  if (pending.value) return;
  pending.value = true;
  errorMessage.value = '';
  try {
    updateUser(await updateMyProfile({ nickname: nickname.value }));
    window.location.hash = '/mypage';
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '저장하지 못했습니다.';
  } finally {
    pending.value = false;
  }
};
</script>

<template>
  <section class="auth-page card member-theme">
    <header class="member-heading">
      <p class="member-eyebrow">{{ t('윷토피아 · 계정 관리') }}</p>
      <h1>{{ t('내 정보 수정') }}</h1>
    </header>
    <p v-if="loading" class="muted" role="status">{{ t('불러오는 중...') }}</p>
    <form v-else-if="!errorMessage" @submit.prevent="submit">
      <p>{{ t('이메일: {email}', { email }) }}</p>
      <label
        >{{ t('닉네임') }}<input v-model="nickname" autocomplete="nickname" maxlength="30" required
      /></label>
      <button class="btn btn-primary" type="submit" :disabled="pending">{{ t('저장') }}</button>
    </form>
    <p class="error" role="alert">{{ errorMessage }}</p>
    <a href="#/mypage">{{ t(errorMessage ? '마이페이지로' : '취소') }}</a>
  </section>
</template>
