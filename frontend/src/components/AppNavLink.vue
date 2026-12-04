<script setup lang="ts">
import { computed } from 'vue';

const props = defineProps<{
  href: string;
  label: string;
  active: boolean;
  brand?: boolean;
}>();

const emit = defineEmits<{
  navigate: [href: string];
}>();

const classes = computed(() => ({
  'nav-brand': props.brand,
  'is-active': props.active,
}));
</script>

<template>
  <a
    :href="`#${href}`"
    class="nav-tab"
    :class="classes"
    :aria-current="active ? 'page' : undefined"
    @click="emit('navigate', href)"
  >
    <slot />
    <span v-if="!brand">{{ label }}</span>
  </a>
</template>
