# components/

둘 이상의 화면에서 재사용하는 Vue SFC를 둔다.

- 반드시 `<script setup lang="ts">`를 사용한다.
- props와 emits는 타입 기반 선언을 사용한다.
- 파생 상태는 `computed`, 변경 가능한 화면 상태는 `ref`/`reactive`로 관리한다.
- DOM 문자열 생성이나 다른 컴포넌트 DOM 직접 조작은 금지한다.
- 구독·타이머·브라우저 이벤트는 `onBeforeUnmount`에서 정리한다.
