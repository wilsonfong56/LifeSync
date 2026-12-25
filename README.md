# LifeSync

An AI calendar assistant: type what you need in plain English ("gym tomorrow at 6 for an hour",
"move my study session to Friday", "what's on this week?") and it adds, moves and deletes events
and answers questions about your schedule. Every change is shown on your calendar first: you
apply it with one click, and can undo it afterwards.

**Try it: https://lifesync-cal.vercel.app** (demo mode needs no sign-in and gives you a private sample calendar; the free server may take about a minute to wake up).
The code also supports Google sign-in on your real Google Calendar; the live site runs demo mode only.

## How it works

```
message ──► ParsingAssistant ──► create ─► CreationAssistant (JSON events + priority)
            (intent routing)  ├─ delete ─► DeletionAssistant picks an event id
                              ├─ reschedule ─► RescheduleAssistant picks an event id and new times
                              ├─ schedule question ─► ChatBot with your next 2 weeks
                              └─ anything else ─► ChatBot
                                     │
          POST /chat returns { reply, proposal }: nothing is saved yet
                                     │
          POST /apply saves the proposal (or an undo) through the visitor's own CalendarStore
          (DbCalendarStore for demos, GoogleCalendarStore for Google users) and returns
          { reply, undo }, the change that reverses it
```

- **Preview, apply, undo.** The chat endpoint only proposes a change; the screen draws it on the
  calendar (new times solid amber, old times struck through) until the visitor applies or dismisses
  it. Applying makes no model call, and the reply carries the exact change that undoes it.
- **Two layouts, one app.** Wide screens get a week board with a command bar underneath; phones get
  a day-by-day agenda with the input at the bottom. Fixed events are solid, ones that can move are
  dashed.

- **One calendar per visitor.** Each request resolves to an owner: a demo token (random, signed by
  the server so made-up tokens are refused, stored only as a hash) or a Google access token checked against Google's tokeninfo
  (it must be issued to this app and carry the calendar scope). Every query filters on that owner,
  and chat memory is kept per owner.
- **The model never gets the last word on ids.** When the model picks an event to delete or move,
  the server only accepts an id that is in that visitor's own upcoming events, and `/apply`
  checks every id again, since the browser sends the proposal back.
- **Time zones.** The browser sends its IANA time zone, so "tomorrow at 6" means the visitor's 6pm,
  not the server's.
- **Free-tier friendly.** Any OpenAI-compatible model works (default: Groq's free tier). Per-visitor
  and per-network hourly limits plus daily totals (AI messages, new demos) protect the quota and the
  database; demo data is deleted after 7 days.

## Stack

Java 17 · Spring Boot 3 · LangChain4j · PostgreSQL (H2 locally) · React · Tailwind ·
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

## How it's hosted

The live demo runs entirely on free tiers: the website on Vercel, the API on Render (it sleeps
after 15 minutes idle, so the first visit can take about a minute), the database on Neon Postgres,
and the model on Groq. Details are in [docs/deployment.md](docs/deployment.md).
