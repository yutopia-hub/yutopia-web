import { computed, onBeforeUnmount, onMounted, ref } from 'vue';

import { carrierStore } from '../store/carrierStore.js';

export interface CarrierPlace {
  id: string;
  title: string;
  typeName?: string;
  address?: string;
  image?: string;
  thumbnail?: string;
  lat?: number | null;
  lng?: number | null;
  memo?: string;
  placeUrl?: string;
  [key: string]: unknown;
}

export function useCarrier() {
  const items = ref<CarrierPlace[]>([...carrierStore.getState().items]);
  let unsubscribe: (() => void) | undefined;

  onMounted(() => {
    unsubscribe = carrierStore.subscribe((state: { items: CarrierPlace[] }) => {
      items.value = [...state.items];
    });
  });
  onBeforeUnmount(() => unsubscribe?.());

  return {
    items,
    count: computed(() => items.value.length),
    contains: (id: string) => items.value.some((item) => item.id === id),
  };
}
