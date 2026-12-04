import { createApp } from 'vue';

import App from './App.vue';
import { startCarrierSync } from './api/carrierSyncApi.js';
import './styles/reset.css';
import './styles/variables.css';
import './styles/global.css';
import './styles/board.css';
import './styles/board-environment.css';
import './styles/account.css';

startCarrierSync();
createApp(App).mount('#app');
