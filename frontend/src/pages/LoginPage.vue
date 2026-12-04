<script setup lang="ts">
import { onMounted, ref } from 'vue';

import { loginRequest } from '../api/authApi.js';
import { useLocale } from '../composables/useLocale';
import { login, isAuthenticated } from '../store/authStore.js';
import { normalizeEmail, validateLogin } from '../utils/validators.js';

const props = defineProps<{ registered?: string }>();
const { t } = useLocale();
const email = ref('');
const password = ref('');
const pending = ref(false);
const errorMessage = ref('');
const errors = ref<Record<string, string>>({});

onMounted(() => {
  if (isAuthenticated()) window.location.hash = '/mypage';
});

const submit = async () => {
  if (pending.value) return;
  const values = { email: email.value, password: password.value };
  errors.value = { ...validateLogin(values) };
  if (Object.keys(errors.value).length) return;

  pending.value = true;
  errorMessage.value = '';
  try {
    const result = await loginRequest({ ...values, email: normalizeEmail(values.email) });
    login(result.user, result.token);
    window.location.hash = '/mypage';
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : t('로그인에 실패했습니다.');
  } finally {
    pending.value = false;
  }
};
</script>

<template>
  <section class="auth-page card member-theme">
    <header class="member-heading">
      <p class="member-eyebrow">{{ t('윷토피아') }}</p>
      <h1>{{ t('로그인') }}</h1>
      <p class="member-description">{{ t('로그인하고 나만의 여행을 이어가세요.') }}</p>
    </header>
    <p v-if="props.registered === 'true'" class="member-notice" role="status">
      {{ t('회원가입이 완료되었습니다. 이메일과 비밀번호로 로그인해 주세요.') }}
    </p>
    <form novalidate @submit.prevent="submit">
      <label>
        {{ t('이메일') }}
        <input v-model="email" type="email" autocomplete="username" maxlength="254" required />
      </label>
      <p class="error field-error" aria-live="polite">{{ errors.email }}</p>
      <label>
        {{ t('비밀번호') }}
        <input v-model="password" type="password" autocomplete="current-password" required />
      </label>
      <p class="error field-error" aria-live="polite">{{ errors.password }}</p>
      <button class="btn btn-primary member-submit" type="submit" :disabled="pending">
        {{ t('로그인') }}
      </button>
    </form>
    <p class="error" role="alert">{{ errorMessage }}</p>
    <div class="form-links member-form-links">
      <a href="#/forgot-password">{{ t('비밀번호 찾기') }}</a>
      <a href="#/signup">{{ t('처음 오셨나요? 회원가입') }}</a>
    </div>
  </section>
</template>
