# LifeSync deployment

**What it is:** where the live demo runs and how to change it.

| Part | Where | Address |
|---|---|---|
| Website (React) | Vercel project `lifesync`, root `Frontend` | https://lifesync-cal.vercel.app (also lifesync-rust-seven.vercel.app) |
| API (Spring Boot, Docker) | Render free web service `lifesync-api`, Oregon, root `Backend`, branch `main` | https://lifesync-api-exh6.onrender.com |
| Database | Neon free Postgres, project `lifesync`, AWS us-west-2 | set through `DATABASE_URL` / `DATABASE_USERNAME` / `DATABASE_PASSWORD` on Render |
| Model | Groq, `openai/gpt-oss-120b` | `LLM_API_KEY` on Render |

## How to update

- **API:** push to `main`, then deploy it by hand: `render deploys create srv-dcmukffb9u1s73adic3g --commit $(git rev-parse HEAD) --wait --confirm` (a few minutes for the Gradle build). The service was created from the CLI without Render's GitHub app, so a push does NOT trigger a deploy (checked 2026-12-24). Deploy the API before the website when both change, since the website calls the new endpoints.
- **Website:** `cd Frontend && npx vercel deploy --prod`. `REACT_APP_API_URL` is set in the Vercel project's
  production environment, so a plain deploy builds against the Render API.
- **Settings:** Render environment variables: `ALLOWED_ORIGINS` must list the website address
  (comma-separated); change it and redeploy.

## Limits to know

- Render free sleeps after 15 minutes idle; the first visit after that waits about a minute
  (the page shows a "waking up" notice).
- Groq free tier on this key: 10 model calls a minute, 100 a day (checked 2026-12-24 from the
  `x-ratelimit-limit-requests` header). Each chat message makes 2 calls, so the API caps the whole
  site at 45 messages a day (`MESSAGES_PER_DAY_TOTAL`).
- Demo calendars are deleted after 7 days.

## How it relates

`Frontend` calls the `Backend` API only; the API is the only thing that talks to the database and the model.
