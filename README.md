# Togglz Hello-World POC — Demo Guide

A minimal Spring Boot app demonstrating [Togglz](https://www.togglz.org/) feature flags:

- **Enum method** — features are declared in [`Features.java`](src/main/java/com/elsevier/st/poc/togglz/demo/Features.java)
- **Database persistence** — feature state lives in PostgreSQL (togglz auto-creates its `togglz` table)
- **Local cache** — the JDBC repository is wrapped in a `CachingStateRepository` (TTL 10 s, configurable via `demo.cache.ttl-millis` / `DEMO_CACHE_TTLMILLIS`)
- **Web console** — unsecured admin UI at [http://localhost:8080/togglz-console](http://localhost:8080/togglz-console)
- **Two activation strategies** — plain ON/OFF and gradual (percentage) rollout

```
 Spring Boot app ──> togglz-core ──> local cache (TTL 10s) ──> JDBC ──> PostgreSQL
       │                                                                 (togglz table)
       └── /togglz-console (admin UI, writes state to the DB)
```

## Prerequisites

Docker with the compose plugin. Ports **8080** and **5432** free.

---

## Demo script

### 0. Before the meeting

Build the image ahead of time so nobody watches Maven download the internet:

```bash
docker compose build
```

### 1. Bring the environment up

```bash
docker compose up -d
docker compose logs -f app     # keep this running in a second terminal for the whole demo
```

Wait for `Started DemoApplication`. Note the startup log line showing the repository setup:

```
Togglz state repository: JDBC (table 'togglz') wrapped in a local cache, TTL=10000 ms
```

### 2. First request — flag is OFF

```bash
./test.sh
# HELLO_WORLD=OFF  user=anon-1a2b3c4d  ->  Hello.
```

The log terminal shows: `HELLO_WORLD feature is DISABLED for user '...' -> serving the old greeting`

### 3. Show how togglz stores state in PostgreSQL

Togglz auto-created its table on first use:

```bash
docker compose exec postgres psql -U togglz -d togglz_demo -c "SELECT * FROM togglz;"
```

At this point the table is **empty** — while a feature has never been saved, togglz falls back to the enum defaults (off). A row appears the first time you save the flag from the console.

Talking point: *this is the entire persistence footprint — one tiny table, no migrations to write.*

### 4. Flip the flag in the web console (binary ON/OFF)

Open **http://localhost:8080/togglz-console** → pencil icon next to *Hello World Feature* → tick **Active** → Save.

```bash
./test.sh
# HELLO_WORLD=ON   user=anon-...  ->  Hello, brave new world! 🚀
```

The log now shows `... ENABLED ...`. Re-run the psql query — now there's one row per saved feature:

```
 feature_name | feature_enabled | strategy_id | strategy_params
--------------+-----------------+-------------+-----------------
 HELLO_WORLD  |               1 |             |
```

**No restart, no deploy.**

> The node you flip the flag on sees the change immediately (the console write invalidates its local cache). Other nodes in a cluster pick it up when their cache TTL expires — see step 6.

### 5. Progressive rollout (gradual strategy)

In the console, edit the feature again: keep **Active** ticked, choose strategy **Gradual rollout**, set **Percentage = 10**, Save.

Each anonymous request gets a random user id; togglz hashes the user name and enables the flag for ~10% of them:

```bash
./test.sh 100
# ...
# Total: 100   ON: 11   OFF: 89   (~11% ON)
```

Now raise the percentage in the console — **20**, then **50**, then **100** — re-running `./test.sh 100` after each change and watching the ratio follow. Check the DB between changes:

```
 feature_name | feature_enabled | strategy_id | strategy_params
--------------+-----------------+-------------+-----------------
 HELLO_WORLD  |               1 | gradual     | percentage=10
```

**Stickiness** — the rollout is deterministic per user, not a dice roll per request. The same user always gets the same verdict for a given percentage:

```bash
./test.sh 10 alice      # 10 requests as "alice": all ON or all OFF, never mixed
./test.sh 10 bob        # bob may land on the other side of the hash
```

### 6. Show the local cache / cluster convergence

Flag changes made *behind the app's back* only become visible when the cache TTL (10 s) expires — exactly what a second cluster node experiences. Set the flag to plain ON (strategy "none") in the console, then update the database directly:

```bash
docker compose exec postgres psql -U togglz -d togglz_demo \
  -c "UPDATE togglz SET feature_enabled = 0 WHERE feature_name = 'HELLO_WORLD';"

./test.sh    # still ON — served from the local cache
sleep 10
./test.sh    # now OFF — cache expired, state re-read from the database
```

Talking point: *nodes converge to the database value within one TTL. Eventual consistency is fine for flags — a shorter TTL means faster propagation but more DB reads.*

### 7. Teardown

```bash
docker compose down -v
```

---

## Talk track (30-min slot: ~20 min talk + demo, ~10 min buffer/Q&A)

| Time | Slide / activity | Key points |
|------|------------------|-----------|
| 0–3 min | Slide 1 — Why feature flags | Decouple **deploy** from **release**; instant kill switch; progressive rollout instead of big-bang; Togglz = mature, actively maintained, zero-infrastructure Java library |
| 3–7 min | Slide 2 — Architecture | Enum = catalogue in code, state in DB; one auto-created table; local cache with 10 s TTL; unsecured console *for the demo only* |
| 7–10 min | Slide 3 — Cluster propagation | Console writes to the DB; each node refreshes its cache independently; convergence ≤ TTL; no coordination, no message bus |
| 10–22 min | **Live demo** (steps 1–6 above) | OFF → console flip → ON; DB row before/after; gradual 10→20→50→100 with `./test.sh 100`; stickiness with `alice`; cache-delay finale |
| 22–25 min | Wrap-up | What production would add: secure the console, flag lifecycle/cleanup, more strategies (users, dates, custom) |
| 25–30 min | Q&A | |

Full spoken script per slide: see [`presentation/SPEAKER_SCRIPT.md`](presentation/SPEAKER_SCRIPT.md). Slides: [`presentation/presentation.pdf`](presentation/presentation.pdf).

## Notes

- Togglz has no dedicated JPA repository; the idiomatic database persistence is `JDBCStateRepository`, which reuses the same datasource Spring Data JPA is configured with.
- Spring Boot is pinned to 3.5.x because togglz 4.4.0 (latest) targets Boot 3.
- The console is deliberately unsecured (`togglz.console.secured=false`) and every request is a "feature admin" — never do this outside a demo.
