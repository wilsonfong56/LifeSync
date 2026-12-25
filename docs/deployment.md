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

## Security and cost (checked 2026-12-25)

- **No surprise bills:** Vercel is on Hobby, Neon on the free plan with no billing account, the Render
  service on the free instance type (free services are suspended at their limits, not billed), and
  the Groq key on the free tier (no card; over the limit it answers 429). Adding a card to Groq or
  Render, or switching the Render service to a paid instance type, is what would change that.
- **Abuse limits:** 45 AI messages a day in total, 30 an hour per visitor; 10 new demos an hour per
  network and 300 a day in total; 60 applied changes an hour per visitor; 200 events per demo.
- **Client IP:** rate limits read `True-Client-IP` / `CF-Connecting-IP` (set by Cloudflare in front of
  Render). The first `X-Forwarded-For` entry is whatever the client sent, so it is only a fallback.
- **Old history:** commits from before the history rewrite (e.g. `6c7472f`, with a 2024 Google OAuth
  token file and a localhost database password) are still served by GitHub by commit id until GitHub
  support purges them.

## Environment variables

All backend settings are listed in `Backend/src/main/resources/application.properties`. The ones
the live API needs: `DATABASE_URL` (`jdbc:postgresql://<host>/<db>?sslmode=require`),
`DATABASE_USERNAME`, `DATABASE_PASSWORD`, `LLM_API_KEY`, `LLM_MODEL` (defaults to
`openai/gpt-oss-120b`), `ALLOWED_ORIGINS` and `DEMO_TOKEN_SECRET` (signs demo sessions; any random
32+ character string; changing it ends every open demo). The website needs `REACT_APP_API_URL`.
`render.yaml` and `Backend/Dockerfile` describe the API service.

## Turning on Google sign-in (not enabled on the live site)

1. Google Cloud console → APIs & Services → enable the **Google Calendar API**.
2. OAuth consent screen: External, add the scopes `openid` and `.../auth/calendar.events`, and add
   test users. Until Google verifies the app, users see an "unverified app" screen and there is a
   lifetime cap of 100 users.
3. Credentials → OAuth client ID → Web application; add the website address (and
   `http://localhost:3000`) as authorized JavaScript origins.
4. Put the client id in `GOOGLE_CLIENT_ID` (Render) and `REACT_APP_GOOGLE_CLIENT_ID` (Vercel), then
   redeploy both.

## How it relates

`Frontend` calls the `Backend` API only; the API is the only thing that talks to the database and the model.
