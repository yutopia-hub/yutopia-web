# pages/

라우트 하나당 Vue SFC 하나를 둔다. `App.vue`의 페이지 매핑과 `useHashRoute.ts`의 라우트 정의를 함께 갱신한다.

- 화면은 `<script setup lang="ts">`와 Vue 템플릿으로 구현한다.
- 라우트 파라미터와 쿼리는 typed props로 받는다.
- 폼은 `v-model`과 `@submit.prevent`를 사용한다.
- 데이터 로딩 중, 빈 상태, 오류, 재시도 상태를 명시적으로 렌더링한다.
- 외부 API 호출은 `api/` 함수를 사용한다.
