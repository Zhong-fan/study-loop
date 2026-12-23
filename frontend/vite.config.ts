import { defineConfig } from 'vite';
import tailwindcss from '@tailwindcss/vite';
import vue from '@vitejs/plugin-vue';
import VueSetupExtend from 'vite-plugin-vue-setup-extend';
import AutoImport from 'unplugin-auto-import/vite';
import Components from 'unplugin-vue-components/vite';
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers';

const proxy = {
    // 本地联调把 /api 转发到网关，避免跨域
    '/api': {
        target: 'http://127.0.0.1:10080',
        changeOrigin: true
    }
};

export default defineConfig({
    base: '/',
    plugins: [
        tailwindcss(),
        vue(),
        VueSetupExtend(),
        AutoImport({
            resolvers: [ElementPlusResolver({ importStyle: false })]
        }),
        Components({
            // main.ts 已引入完整样式，按页追加样式入口会触发 Vite 重新优化并刷新页面。
            resolvers: [ElementPlusResolver({ importStyle: false })]
        })
    ],
    optimizeDeps: {
        include: ['element-plus/es']
    },
    server: {
        watch: { ignored: ['**/components.d.ts', '**/auto-imports.d.ts'] },
        warmup: {
            clientFiles: ['./src/views/pages/login.vue', './src/views/home.vue', './src/views/dashboard.vue']
        },
        host: '127.0.0.1',
        port: 5173,
        proxy
    },
    preview: {
        host: '127.0.0.1',
        port: 4173,
        proxy
    },
    resolve: {
        alias: {
            '@': '/src',
            '~': '/src/assets'
        }
    },
    define: {
        __VUE_PROD_HYDRATION_MISMATCH_DETAILS__: 'true'
    }
});

