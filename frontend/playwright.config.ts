import { defineConfig } from "@playwright/test";
export default defineConfig({
  testDir: "e2e",
  workers: 1,
  timeout: 90000,
  expect: { timeout: 15000 },
  use: {
    baseURL: process.env.TEST_URL || "http://127.0.0.1:5173",
    launchOptions: { executablePath: process.env.CHROMIUM_BIN },
  },
});
