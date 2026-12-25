# LifeSync

An AI calendar assistant: type what you need in plain English ("gym tomorrow at 6 for an hour",
"move my study session to Friday", "what's on this week?") and it adds, moves and deletes events
and answers questions about your schedule.

**Try it: https://lifesync-rust-seven.vercel.app** (demo mode needs no sign-in and gives you a private sample calendar; the free server may take about a minute to wake up). Google sign-in
works on your real Google Calendar (open to approved testers while the app is in Google's review).

## How it works

```
message ──► ParsingAssistant ──► create ─► CreationAssistant (JSON events) ─► PriorityAssistant
            (intent routing)  ├─ delete / reschedule ─► DeletionAssistant picks an event id
                              ├─ schedule question ─► ChatBot with your next 2 weeks
                              └─ anything else ─► ChatBot
                                                 │
                         every write goes through the visitor's own CalendarStore
                         (DbCalendarStore for demos, GoogleCalendarStore for Google users)
```

- **One calendar per visitor.** Each request resolves to an owner: a demo token (random, issued by
  the server, stored only as a hash) or a Google access token checked against Google's tokeninfo
  (it must be issued to this app and carry the calendar scope). Every query filters on that owner,
  and chat memory is kept per owner.
- **The model never gets the last word on ids.** When the model picks an event to delete or move,
  the server only accepts an id that is in that visitor's own upcoming events.
- **Time zones.** The browser sends its IANA time zone, so "tomorrow at 6" means the visitor's 6pm,
  not the server's.
- **Free-tier friendly.** Any OpenAI-compatible model works (default: Groq's free tier). Per-visitor
  and per-network hourly limits plus a daily total protect the quota; demo data is deleted after 7 days.

## Stack

Java 17 · Spring Boot 3 · LangChain4j · PostgreSQL (H2 locally) · React · FullCalendar · Tailwind ·
Google Identity Services + Calendar API

## Run locally

```bash
# Backend: in-memory H2 database, http://localhost:8080
cd Backend
LLM_API_KEY=<your Groq key> ./gradlew bootRun

# Frontend: http://localhost:3000
cd Frontend
npm install
npm start
```

Tests (the LLM is replaced by a scripted fake, so no key is needed): `cd Backend && ./gradlew test`.

## Deploy for free

| Part | Host | Notes |
|---|---|---|
| Frontend | Vercel | Root directory `Frontend`; set `REACT_APP_API_URL` (and `REACT_APP_GOOGLE_CLIENT_ID` for Google sign-in) |
| API | Render free web service | `render.yaml` blueprint, Docker, `Backend/Dockerfile`. Sleeps after 15 min idle; the page shows a "waking up" notice |
| Database | Neon free Postgres | `DATABASE_URL=jdbc:postgresql://<host>/<db>?sslmode=require` plus `DATABASE_USERNAME` / `DATABASE_PASSWORD` |
| Model | Groq free tier | `LLM_API_KEY`; `LLM_MODEL` defaults to `openai/gpt-oss-120b` |

Backend environment variables: see `Backend/src/main/resources/application.properties`.
Set `ALLOWED_ORIGINS` to the Vercel URL.

### Optional: Google sign-in

1. Google Cloud console → APIs & Services → enable the **Google Calendar API**.
2. OAuth consent screen: External, add the scopes `openid` and `.../auth/calendar.events`, and add
   yourself (and anyone else) as test users. Until Google verifies the app, users see an
   "unverified app" screen and there is a lifetime cap of 100 users.
3. Credentials → OAuth client ID → Web application; add the Vercel URL (and `http://localhost:3000`)
   as authorized JavaScript origins.
4. Put the client id in `GOOGLE_CLIENT_ID` (Render) and `REACT_APP_GOOGLE_CLIENT_ID` (Vercel).
