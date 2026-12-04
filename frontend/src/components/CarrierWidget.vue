<script setup lang="ts">
import { nextTick, ref } from 'vue';

import { useCarrier, type CarrierPlace } from '../composables/useCarrier';
import { useLocale } from '../composables/useLocale';
import { clearCarrier, removeFromCarrier, updateCarrierMemo } from '../store/carrierStore.js';
import CarrierIcon from './CarrierIcon.vue';
import '../styles/carrier.css';

const emit = defineEmits<{
  locate: [place: CarrierPlace];
  aiCourse: [];
}>();

const { items, count } = useCarrier();
const { t } = useLocale();
const expanded = ref(false);
const open = ref(false);
const editingId = ref<string | null>(null);
const memoDraft = ref('');
const memoInput = ref<HTMLTextAreaElement | null>(null);

const close = () => {
  open.value = false;
  editingId.value = null;
};
const toggleMenu = () => {
  expanded.value = !expanded.value;
  if (!expanded.value) close();
};
const startEdit = async (item: CarrierPlace) => {
  editingId.value = item.id;
  memoDraft.value = item.memo ?? '';
  await nextTick();
  memoInput.value?.focus();
};
const saveMemo = (id: string) => {
  updateCarrierMemo(id, memoDraft.value);
  editingId.value = null;
};
const locate = (item: CarrierPlace) => {
  close();
  emit('locate', item);
};
const showDetail = (item: CarrierPlace) => {
  if (item.placeUrl) window.open(item.placeUrl, '_blank', 'noopener');
  else window.location.hash = `/map/details/${encodeURIComponent(item.id)}`;
};
const clearAll = () => {
  if (window.confirm(t('보따리에 담은 관광지를 모두 비울까요?'))) clearCarrier();
};
const openAi = () => {
  expanded.value = false;
  close();
  emit('aiCourse');
};
</script>

<template>
  <div class="carrier-widget" :class="{ 'is-open': open, 'is-expanded': expanded }">
    <section v-if="open" class="carrier-panel" :aria-label="t('내 보따리')">
      <header class="carrier-panel__head">
        <h2>
          {{ t('내 보따리') }} <span class="muted">{{ t('{count}곳', { count }) }}</span>
        </h2>
        <button type="button" class="carrier-panel__close" :aria-label="t('닫기')" @click="close">
          &times;
        </button>
      </header>
      <ul v-if="items.length" class="carrier-list">
        <li v-for="item in items" :key="item.id" class="carrier-item">
          <div class="carrier-item__main">
            <img
              v-if="item.thumbnail"
              class="carrier-item__thumb"
              :src="item.thumbnail"
              alt=""
              loading="lazy"
            />
            <span v-else class="carrier-item__thumb is-fallback">{{ item.title.charAt(0) }}</span>
            <div class="carrier-item__text">
              <strong>{{ item.title }}</strong
              ><span class="muted"
                >{{ item.typeName }}{{ item.address ? ` · ${item.address}` : '' }}</span
              >
            </div>
          </div>
          <form
            v-if="editingId === item.id"
            class="carrier-memo-form"
            @submit.prevent="saveMemo(item.id)"
          >
            <textarea
              ref="memoInput"
              v-model="memoDraft"
              rows="3"
              maxlength="200"
              :placeholder="t('예) 오전에 가기, 입장권 미리 예매')"
            />
            <div class="carrier-memo-form__actions">
              <button type="button" class="btn" @click="editingId = null">{{ t('취소') }}</button
              ><button class="btn btn-primary" type="submit">{{ t('저장') }}</button>
            </div>
          </form>
          <p v-else-if="item.memo" class="carrier-item__memo">{{ item.memo }}</p>
          <div v-if="editingId !== item.id" class="carrier-item__actions">
            <button type="button" class="carrier-link" @click="locate(item)">
              {{ t('지도에서 보기') }}
            </button>
            <button type="button" class="carrier-link" @click="showDetail(item)">
              {{ t('상세정보') }}
            </button>
            <button type="button" class="carrier-link" @click="startEdit(item)">
              {{ t(item.memo ? '메모 수정' : '메모 추가') }}
            </button>
            <button
              type="button"
              class="carrier-link carrier-link--danger"
              @click="removeFromCarrier(item.id)"
            >
              {{ t('삭제') }}
            </button>
          </div>
        </li>
      </ul>
      <p v-else class="carrier-panel__empty muted">
        {{ t('아직 담은 관광지가 없어요.') }}<br />{{
          t('지도에서 핀을 눌러 보따리에 담아보세요.')
        }}
      </p>
      <footer v-if="items.length" class="carrier-panel__foot">
        <button type="button" class="carrier-link carrier-link--danger" @click="clearAll">
          {{ t('전체 비우기') }}
        </button>
      </footer>
    </section>
    <div id="fab-dial" class="fab-dial" :inert="!expanded || undefined">
      <button
        type="button"
        class="carrier-button fab-option"
        :aria-expanded="open"
        @click="open = !open"
      >
        <CarrierIcon :size="40" /><span v-if="count" class="carrier-button__count">{{
          count > 99 ? '99+' : count
        }}</span
        ><span class="fab-option__label">{{ t('보따리') }}</span>
      </button>
      <button
        type="button"
        class="carrier-button fab-option fab-option--ai"
        :aria-label="t('AI 코스 추천')"
        @click="openAi"
      >
        <span class="fab-ai-icon" aria-hidden="true">✨</span
        ><span class="fab-option__label">{{ t('AI 코스 추천') }}</span>
      </button>
    </div>
    <button
      type="button"
      class="carrier-button fab-menu"
      :aria-expanded="expanded"
      aria-controls="fab-dial"
      :aria-label="t(expanded ? '메뉴 닫기' : '메뉴 열기')"
      @click="toggleMenu"
    >
      <span class="fab-menu__bars" aria-hidden="true"><i /><i /><i /></span
      ><span v-if="!expanded && count" class="carrier-button__count">{{
        count > 99 ? '99+' : count
      }}</span>
    </button>
  </div>
</template>
