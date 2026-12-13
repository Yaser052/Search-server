# Global Stratum Hunter

Worldwide SHA-256 & SHA-256d Cryptocurrency Mining Pool and Public Stratum V1 Discovery, Validation, Network Benchmarking, and Bitaxe Gamma 1370 Ranking Platform for Android.

## Architecture & Modules

Built with Kotlin, Jetpack Compose, Material 3, Room, WorkManager, Retrofit/OkHttp, Jsoup, and Kotlin Serialization using Clean Architecture + MVVM:

- `:app` — Material 3 Jetpack Compose UI (13+ screens, interactive Global Discovery Map, EN/AR bilingual + RTL support, Dark/Light themes), WorkManager background workers, TXT/CSV/JSON export.
- `:core` — Domain models, SSRF/URL safety validator, deterministic IDs, and published-metadata region classifier.
- `:coin-registry` — Dynamic SHA-256 / SHA-256d coin discovery and authoritative technical algorithm verification (`Sha256AlgorithmVerifier`, rejecting non-PoW/wrapped tokens).
- `:pool-registry` — Pool classification (`SOLO`, `PPLNS`, `PPS`, `FPPS`, `PROP`, `MERGED`) and cross-source merging.
- `:endpoint-extractor` — Multi-format (`HTML`, `JS`, `JSON`, `XML`, `YAML`, `TXT`) and multilingual Stratum endpoint extractor + deduplicator (`IPv4`, `IPv6`, regional subdomains, distinct ports preserved).
- `:source-adapters` — Polite `robots.txt`-compliant, rate-limited public adapters (Mempool.space, Blockchain.info, Mining directories, official pool docs with recursive same-host link discovery, GitHub public configs, Common Crawl CDX, optional user-configured search API).
- `:stratum-client` — Real Stratum V1 TCP & TLS socket client implementing JSON-RPC line framing (`mining.subscribe`), TLS certificate verification, and separate TCP/TLS/Stratum timing (modular interface ready for Stratum V2).
- `:endpoint-validator` — 10-stage verification pipeline (`DISCOVERED` through `STRATUM_VERIFIED`, `OFFLINE`, `UNSUPPORTED_PROTOCOL`).
- `:network-benchmark` — Device-local repeated benchmarking (5 / 10 / 20 / 50 attempts) measuring DNS, TCP, TLS, Stratum subscribe, average, min, max, median, standard deviation, jitter, success/timeout/reconnection rates, and stability score.
- `:ranking-engine` — Transparent 0–100 scoring engine with configurable weights, unverified endpoint capping, and dedicated **Bitaxe Gamma 1370 (BM1370)** evaluator.
- `:local-database` — Room persistence (`coins`, `mining_pools`, `stratum_endpoints`, `discovery_sources`, `benchmarks`, `discovery_history`, `endpoint_history`) + DataStore user preferences.
- `:backend-client` — Optional SSRF-guarded aggregator backend REST client (not required for local discovery or benchmarking).

## Honest Engineering Principles

- Never fabricates fake mining pools, coins, or endpoints.
- Respects `robots.txt`, rate limits, and access boundaries (does not bypass CAPTCHAs or login walls).
- Never reports TCP reachability alone as Stratum verified; requires valid Stratum `mining.subscribe` response.
- Never submits mining shares (`mining.submit`) or authorizes workers during discovery.
- Clearly states that Bitaxe latency optimization reduces stale shares but does not alter mathematical block-finding probability.
- Clearly states that world map regions reflect published pool metadata/subdomains (approximate geolocation, never inferred from the user's device location).

## Building & Testing

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest
```
