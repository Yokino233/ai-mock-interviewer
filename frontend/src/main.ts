import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import { setupAxiosAuth } from './utils/auth'
import { applyServerUrl } from './utils/serverConfig'

applyServerUrl()
setupAxiosAuth(router)
createApp(App).use(router).use(ElementPlus).mount('#app')
