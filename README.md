# NutriScan

A mobile app that tracks calories and macros from **nutrition label photos, meal photos, typed descriptions and barcodes**, using **Cloudflare Workers AI** for recognition and **USDA FoodData Central** / the label itself for the numbers. The AI never invents calories.

> **One app for two assignments.** This project is submitted for **both** course assignments (A: external API integration with ≥ 2 Cloudflare models; B: AI-integrated app). The full requirements map follows in Phase 8.

**Stack:** Spring Boot 4 (Java 21) · PostgreSQL + Flyway · React Native / Expo (JavaScript) · Cloudflare Workers AI · USDA FoodData Central

🚧 Work in progress. See [`PROGRESS.md`](PROGRESS.md) for the current status and [`PLAN.md`](PLAN.md) for the build plan.

## Repository layout
```
backend/   Spring Boot API (keeps all API keys server-side)
mobile/    Expo app (iPhone, Expo Go)
docs/      design reference, defense notes, screenshots
scripts/   one-off test scripts (Phase 0)
samples/   test images
```
