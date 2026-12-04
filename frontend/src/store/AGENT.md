# store/

인증·보따리처럼 페이지 사이에서 유지되는 상태와 저장소 동기화만 둔다.

- Vue 화면에서는 `composables/useAuth.ts`, `useCarrier.ts` 같은 어댑터로 구독한다.
- 구독은 컴포넌트 해제 시 반드시 정리한다.
- `setState`에는 patch만 넘기며 기존 state 객체를 직접 변경하지 않는다.
- 페이지 전용 상태는 해당 SFC의 `ref`/`reactive`에 둔다.
