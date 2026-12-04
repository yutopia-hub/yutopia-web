import { computed, onBeforeUnmount, onMounted, ref } from 'vue';

import { authStore } from '../store/authStore.js';

export interface Member {
  id?: string | number;
  email: string;
  nickname: string;
}

interface AuthState {
  user: Member | null;
  token: string | null;
}

export function useAuth() {
  const state = ref<AuthState>(authStore.getState() as AuthState);
  let unsubscribe: (() => void) | undefined;

  onMounted(() => {
    unsubscribe = authStore.subscribe((next: AuthState) => (state.value = next));
  });
  onBeforeUnmount(() => unsubscribe?.());

  return {
    state,
    user: computed(() => state.value.user),
    isAuthenticated: computed(() => Boolean(state.value.token)),
  };
}
