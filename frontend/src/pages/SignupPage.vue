<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';

import { signupRequest } from '../api/authApi.js';
import { useLocale } from '../composables/useLocale';
import { isAuthenticated } from '../store/authStore.js';
import { normalizeEmail, validateSignup } from '../utils/validators.js';

const { t } = useLocale();
const form = reactive({ nickname: '', email: '', password: '', passwordConfirm: '' });
const errors = ref<Record<string, string>>({});
const errorMessage = ref('');
const pending = ref(false);

onMounted(() => {
  if (isAuthenticated()) window.location.hash = '/mypage';
});

const submit = async () => {
  if (pending.value) return;
  errors.value = { ...validateSignup(form) };
  if (Object.keys(errors.value).length) return;
  pending.value = true;
  errorMessage.value = '';
  try {
    await signupRequest({
      ...form,
      nickname: form.nickname.trim(),
      email: normalizeEmail(form.email),
    });
    window.location.hash = '/login?registered=true';
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : t('회원가입에 실패했습니다.');
  } finally {
    pending.value = false;
  }
};
</script>

<template>
  <section class="auth-page card member-theme">
    <header class="member-heading">
      <p class="member-eyebrow">{{ t('윷토피아') }}</p>
      <h1>{{ t('회원가입') }}</h1>
      <p class="member-description">{{ t('회원가입하고 나만의 여행 기록을 시작하세요.') }}</p>
    </header>
    <form novalidate @submit.prevent="submit">
      <label
        >{{ t('닉네임')
        }}<input v-model="form.nickname" autocomplete="nickname" maxlength="30" required
      /></label>
      <p class="hint">{{ t('한글·영문·숫자·_·-로 2~30자') }}</p>
      <p class="error field-error">{{ errors.nickname }}</p>
      <label
        >{{ t('이메일')
        }}<input v-model="form.email" type="email" autocomplete="username" maxlength="254" required
      /></label>
      <p class="error field-error">{{ errors.email }}</p>
      <label
        >{{ t('비밀번호')
        }}<input
          v-model="form.password"
          type="password"
          autocomplete="new-password"
          maxlength="64"
          required
      /></label>
      <p class="hint">{{ t('공백 없이 영문과 숫자를 포함한 8~64자') }}</p>
      <p class="error field-error">{{ errors.password }}</p>
      <label
        >{{ t('비밀번호 확인')
        }}<input
          v-model="form.passwordConfirm"
          type="password"
          autocomplete="new-password"
          maxlength="64"
          required
      /></label>
      <p class="error field-error">{{ errors.passwordConfirm }}</p>
      <button type="submit" class="btn btn-primary member-submit" :disabled="pending">
        {{ t('회원가입') }}
      </button>
    </form>
    <p class="error" role="alert">{{ errorMessage }}</p>
    <a class="member-back-link" href="#/login">{{ t('이미 계정이 있나요? 로그인') }}</a>
  </section>
</template>
