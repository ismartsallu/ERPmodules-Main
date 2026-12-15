# ERP Frontend

React 19 + Vite 6 + Tailwind CSS v4 frontend organized using a feature-driven modular layout (`src/app`, `src/components`, `src/features`, `src/lib`).

## Commands

```bash
npm install
npm run dev          # Vite dev server on http://localhost:5173 (proxies /api -> http://localhost:5002)
npm test -- --run    # Run Vitest unit and component tests
npm run build        # Build production assets into dist/
```

## Production Serving

The included `Dockerfile` builds the static SPA bundle with Node 22 and serves it via Nginx (`nginx.conf`), forwarding `/api/*` and `/actuator/health` to the backend container. Set `VITE_API_BASE_URL` at build time if hosting static assets on a separate origin.
