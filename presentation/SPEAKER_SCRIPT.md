# Speaker script — Togglz POC (30-min slot, aim 20–25 min)

## Slide 1 — Why feature flags (0:00–3:00)

> "Today I want to show you feature flags in practice, using Togglz — an open-source, actively maintained feature-flag library for the JVM.
>
> The core idea: **separate deploying code from releasing it**. The code for a new feature ships to production dark, behind a flag, and we turn it on when *we* decide — not when the deploy pipeline finishes.
>
> That gives us three things. First, a **kill switch**: if a feature misbehaves in production, we turn it off in seconds — no rollback, no redeploy, no incident bridge waiting on a pipeline. Second, **progressive rollout**: instead of big-bang releases we expose a feature to 10% of users, watch the metrics, then 20, 50, 100. Third, all of this happens **at runtime** through a small web console.
>
> Togglz uses what it calls the *enum method* — you can see it on the right. Every flag is a constant in a Java enum, so the catalogue of flags is code: typo-proof, refactorable, reviewable in a PR. But the *state* of each flag — on, off, at what percentage — is data, living in our database."

## Slide 2 — Architecture (3:00–7:00)

> "Here's everything that's running in the demo — and notably, there's no extra infrastructure. No LaunchDarkly subscription, no flag service to operate.
>
> The Spring Boot app asks togglz-core 'is HELLO_WORLD active?' on every request. Togglz reads feature state through a chain: a **local in-memory cache** in front of a **JDBC repository** that points at the same PostgreSQL the app already uses. Togglz creates its own table — literally one row per feature holding: enabled or not, which strategy, and the strategy parameters. I'll show you the actual table in a minute.
>
> The cache is the interesting part. Feature state is tiny — bytes per flag — so every node keeps all of it in memory and only re-reads the database when the TTL expires. Ours is 10 seconds, and it's just a config property. So the flag check on the hot path costs nothing.
>
> And the orange box: the Togglz **web console**, served by the app itself. That's where we'll flip flags. For the demo it's wide open; in production you'd put it behind admin authentication."

## Slide 3 — Propagation in a cluster (7:00–10:00)

> "One question always comes up: with a local cache on every node, what happens in a cluster when I flip a flag?
>
> The database is the single source of truth. When I flip a flag in the console on Node A, that write goes straight to the database and Node A's own cache is invalidated — so Node A serves the new value immediately. Nodes B and C don't know anything happened. They just keep serving their cached value until their TTL expires — at most 10 seconds — then re-read the database and pick up the change.
>
> So the cluster is **eventually consistent, with a hard bound: one TTL**. For up to 10 seconds, different nodes may answer differently. For feature flags that's perfectly fine — nothing breaks if one user sees the new greeting a few seconds before another. And there's a dial: if 10 seconds is too slow, lower the TTL; the only cost is one more database read per node per TTL. No cache bus, no pub/sub, nothing to operate.
>
> That's the theory — let's see it run."

## Live demo (10:00–22:00) — follow README.md steps 1–6

- **Setup** (~1 min): `docker compose up -d`, show logs terminal, point out the startup line `JDBC (table 'togglz') wrapped in a local cache, TTL=10000 ms`.
- **Flag OFF** (~1 min): `./test.sh` → old greeting; show DISABLED log line.
- **The table** (~2 min): psql `SELECT * FROM togglz;` → auto-created, still empty ("until a flag is saved, the enum defaults apply — this is togglz's entire persistence footprint").
- **Flip ON in console** (~2 min): flip, `./test.sh` → new greeting 🚀, ENABLED log line, re-run psql: one row, `feature_enabled = 1`. Say: "no restart, no deploy."
- **Gradual rollout** (~4 min): strategy = Gradual rollout, percentage 10 → `./test.sh 100` → ~10% ON. Raise to 20, 50, 100, re-running each time. Show psql: `strategy_id = gradual, percentage=...`. Then stickiness: `./test.sh 10 alice` — same user, same verdict every time; "it's a hash of the user, not a dice roll — a user doesn't flicker between old and new behaviour."
- **Cache finale** (~3 min): set flag plain ON, then `UPDATE togglz SET feature_enabled = 0 ...` directly in psql — "this is what a change made by *another node* looks like to this app." `./test.sh` → still ON (cached). Count ten seconds. `./test.sh` → OFF. "That's the TTL convergence from slide 3, live."

## Wrap-up (22:00–25:00)

> "To recap: flags declared as an enum in code, state in one auto-created Postgres table, a local cache that makes checks free and gives bounded eventual consistency in a cluster, a web console to operate it, and progressive rollout out of the box.
>
> Going from this POC to production is mostly: secure the console, agree a flag lifecycle so retired flags get deleted from the enum, and pick the strategies you need — togglz also ships user-list, date-based, server-IP strategies, and custom ones are a small interface.
>
> Questions?"

*(25:00–30:00 — Q&A buffer.)*

## Likely questions — prepared answers

- **"What if the database is down?"** — Togglz serves from the cache while it's valid; on a cold start with no DB you'd get the enum defaults (all off unless annotated `@EnabledByDefault`). The flag check itself never throws into your business code.
- **"Why not Spring's own `@ConditionalOnProperty`?"** — Properties need a restart/redeploy; flags change at runtime and can be per-user.
- **"Why not LaunchDarkly/Unleash?"** — Valid at scale (analytics, targeting UIs, audit). Togglz's trade: zero infra, zero per-seat cost, state in a DB we already run.
- **"Is 10 s of inconsistency a problem?"** — Only if two features must flip atomically together; then group them behind one flag. For a single flag, mixed state for seconds is harmless.
- **"How does gradual rollout pick users?"** — Deterministic hash of the user id vs the percentage — sticky per user, no session storage needed.
