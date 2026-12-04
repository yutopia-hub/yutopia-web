<script setup lang="ts">
withDefaults(defineProps<{ size?: number }>(), { size: 44 });
</script>

<template>
  <svg class="carrier-icon" :width="size" :height="size" viewBox="0 0 48 48" aria-hidden="true">
    <defs>
      <clipPath id="carrier-body-clip-vue">
        <path
          d="M9 24C9 15.5 15.5 11 24 11C32.5 11 39 15.5 39 24C39 35 31.5 44 24 44C16.5 44 9 35 9 24Z"
        />
      </clipPath>
    </defs>
    <g clip-path="url(#carrier-body-clip-vue)">
      <rect x="9" y="11" width="6.5" height="33" fill="#e0356b" />
      <rect x="15.5" y="11" width="6" height="33" fill="#f08a24" />
      <rect x="21.5" y="11" width="5.5" height="33" fill="#f4c430" />
      <rect x="27" y="11" width="6" height="33" fill="#6fb544" />
      <rect x="33" y="11" width="6" height="33" fill="#7a5ec9" />
    </g>
    <path
      fill="#d93838"
      d="M16 14.5C16 9.5 17.7 5 20 6.7C21 3.5 23.2 3 24 6.2C24.8 3 27 3.5 28 6.7C30.3 5 32 9.5 32 14.5C28.3 11.3 19.7 11.3 16 14.5Z"
    />
    <path
      fill="#d93838"
      d="M11 23C10 18 12.5 13.5 17 12C15.5 16.5 15.3 20 16.5 24C14.5 24 12.3 23.8 11 23Zm26 0c1-5-1.5-9.5-6-11 1.5 4.5 1.7 8 .5 12 2 0 4.2-.2 5.5-1Z"
    />
    <path
      fill="none"
      stroke="#f4c430"
      stroke-width="1.6"
      stroke-linecap="round"
      d="M24 17.5C21 14.5 17 14.8 16.3 17 15.6 19.2 18.5 20.3 24 17.5Zm0 0c3-3 7-2.7 7.7-.5.7 2.2-2.2 3.3-7.7.5ZM22 18.3c-2 2.7-3 5.2-2 8.2m6-8.2c2 2.7 3 5.2 2 8.2"
    />
    <path d="M9.5 20.5Q24 17 38.5 20.5V24Q24 20.5 9.5 24Z" fill="#f4c430" />
    <g transform="translate(24 30) rotate(45)">
      <rect
        x="-6.5"
        y="-6.5"
        width="13"
        height="13"
        rx="2.5"
        fill="#fff"
        stroke="#3f9b8f"
        stroke-width="1.4"
      />
    </g>
    <text x="24" y="33.5" text-anchor="middle" font-size="9" font-weight="700" fill="#222">福</text>
  </svg>
</template>
