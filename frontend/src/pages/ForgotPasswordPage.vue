<script setup lang="ts">
import { computed, reactive, ref } from 'vue';

import { requestPasswordReset, resetPassword } from '../api/authApi.js';
import { useLocale } from '../composables/useLocale';
import { logout } from '../store/authStore.js';

const props = defineProps<{ token?: string }>();
const { t } = useLocale();
const form = reactive({ email: '', password: '', passwordConfirm: '' });
const pending = ref(false);
const errorMessage = ref('');
const completed = ref(false);
const resetToken = ref('');
const isReset = computed(() => Boolean(props.token));

const submit = async () => {
  if (pending.value) return;
  pending.value = true;
  errorMessage.value = '';
  try {
    if (!isReset.value) {
      const result = await requestPasswordReset({ email: form.email });
      resetToken.value = result.resetToken ?? '';
    } else {
      if (form.password !== form.passwordConfirm)
        throw new Error('비밀번호 확인이 일치하지 않습니다.');
      await resetPassword({ token: props.token, password: form.password });
      logout();
    }
    completed.value = true;
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '요청을 처리하지 못했습니다.';
  } finally {
    pending.value = false;
  }
};
</script>

<template>
  <section class="auth-page card">
    <h1>{{ isReset ? t('새 비밀번호 설정') : t('비밀번호 찾기') }}</h1>
    <template v-if="!completed">
      <p v-if="!isReset">{{ t('가입한 이메일로 비밀번호 재설정 링크를 요청하세요.') }}</p>
      <form @submit.prevent="submit">
        <template v-if="isReset">
          <label
            >{{ t('새 비밀번호')
            }}<input v-model="form.password" type="password" autocomplete="new-password" required
          /></label>
          <p class="hint">{{ t('공백 없이 영문과 숫자를 포함한 8~64자') }}</p>
          <label
            >{{ t('새 비밀번호 확인')
            }}<input
              v-model="form.passwordConfirm"
              type="password"
              autocomplete="new-password"
              required
          /></label>
        </template>
        <label v-else
          >{{ t('이메일') }}<input v-model="form.email" type="email" autocomplete="email" required
        /></label>
        <button class="btn btn-primary" type="submit" :disabled="pending">
          {{ isReset ? t('비밀번호 변경') : t('재설정 링크 요청') }}
        </button>
      </form>
    </template>
    <div v-else role="status">
      <p>
        {{
          isReset
            ? '비밀번호를 변경했습니다. 새 비밀번호로 로그인해 주세요.'
            : '가입된 이메일이면 재설정 안내가 제공됩니다.'
        }}
      </p>
      <a v-if="resetToken" :href="`#/forgot-password?token=${encodeURIComponent(resetToken)}`"
        >새 비밀번호 설정하기</a
      >
    </div>
    <p class="error" role="alert">{{ errorMessage }}</p>
    <a href="#/login">{{ t('로그인으로') }}</a>
  </section>
</template>
