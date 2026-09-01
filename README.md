# LifeSync

Calendar assistant that turns natural-language requests into Google Calendar events.

MS CS project. Backend is Spring Boot + LangChain4j; frontend is React; events persist in PostgreSQL and sync to Google Calendar.

## What it does
- Routes a user message through specialist assistants: parse intent, create, delete, reschedule, prioritize
- Labels events as static (meetings) vs reschedulable (gym, study) and assigns a priority
- Writes the structured event to Google Calendar and the local database
- Can answer schedule questions from stored events

## Stack
Java · Spring Boot · LangChain4j · OpenAI · React · PostgreSQL · Google Calendar API · GCP

## Layout
```
Backend/   Spring Boot API, assistants, Calendar + JPA
Frontend/  React UI
```

## Note
This is a course/project codebase, not a production deploy. The interesting part is the assistant routing in `Backend/src/main/java/App/service/`.
