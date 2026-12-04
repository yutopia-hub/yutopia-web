# 윷토피아 프론트엔드 (Vue 3)

여행지를 보따리에 담아 윷판에서 여행하는 보드게임형 여행 계획 서비스. Vue 3, TypeScript, Vite로 구현하며 백엔드는 `../backend`의 Spring Boot 애플리케이션이다.

## 스택과 구조

- Vue 3 SFC: 모든 화면과 UI는 `<script setup lang="ts">`로 작성한다.
- 라우팅: `composables/useHashRoute.ts`가 기존 hash URL 계약을 유지한다.
- 상태: 화면 로컬 상태는 `ref`, `reactive`, `computed`; 공유 저장 상태는 `store/`와 Vue composable로 연결한다.
- `pages/`: 라우트 화면, `components/`: 재사용 UI, `api/`: 통신, `algorithm/`: 순수 알고리즘, `styles/`: 전역 CSS.

## 핵심 규칙

- Options API, HTML 문자열 렌더링, `innerHTML`, 전역 이벤트 위임을 사용하지 않는다.
- 컴포넌트 통신은 타입 기반 `defineProps`와 `defineEmits`를 사용한다.
- 외부 SDK가 컨테이너를 요구하는 카카오맵 오버레이만 명시적인 DOM 경계로 허용한다. 일반 UI는 Vue 템플릿으로 렌더링한다.
- API 호출은 `src/api/`를 거치고, 화면에서 응답 오류와 로딩 상태를 처리한다.
- `VITE_USE_MOCK=true`일 때 목업 데이터로 동작해야 한다.
- 관광지 id와 외부 시스템 코드는 사용자 화면에 노출하지 않는다.

## 주요 라우트

- `/board`, `/board/:id`: Vue 기반 윷판
- `/map`, `/map/details/:id`: 여행지 검색·지도·상세
- `/mypage`, `/mypage/edit`: 마이페이지·회원정보
- `/login`, `/signup`, `/forgot-password`: 인증

## 검증

변경 후 `npm run typecheck`, `npm run build`, `npm test`, `npm run lint`를 실행한다. 브라우저 스모크 검사는 개발 서버와 디버깅 포트 9222의 Chrome을 실행한 뒤 `node scripts/check-vue-smoke.js`로 수행한다.
