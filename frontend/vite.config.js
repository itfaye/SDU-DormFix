import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";

// During development, /api requests are forwarded to the Spring Boot backend.
export default defineConfig({
  plugins: [react()],
  test: {
    environment: "jsdom",
    setupFiles: ["./src/test/setup.js"],
    css: false,
  },
  server: {
    port: 5173,
    proxy: {
      "/api": "http://localhost:8080",
      "/uploads": "http://localhost:8080",
    },
  },
});
