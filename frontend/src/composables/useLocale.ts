import { onBeforeUnmount, onMounted, ref } from 'vue';

import { getLang, setLang, t } from '../i18n/i18n.js';

export function useLocale() {
  const locale = ref<'ko' | 'en'>(getLang() as 'ko' | 'en');
  const sync = () => (locale.value = getLang() as 'ko' | 'en');

  onMounted(() => window.addEventListener('langchange', sync));
  onBeforeUnmount(() => window.removeEventListener('langchange', sync));

  return {
    locale,
    t,
    toggleLocale: () => setLang(locale.value === 'ko' ? 'en' : 'ko'),
  };
}
