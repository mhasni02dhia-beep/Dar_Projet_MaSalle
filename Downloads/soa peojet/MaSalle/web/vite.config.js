var _a;
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
export default defineConfig({
    plugins: [react()],
    server: {
        proxy: {
            '/api': {
                target: ((_a = process.env.MASALLE_REST_URL) === null || _a === void 0 ? void 0 : _a.replace(/\/api\/?$/, '')) || 'http://localhost:8080',
                changeOrigin: true,
            },
        },
    },
});
