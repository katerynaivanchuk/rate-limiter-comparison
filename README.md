# Rate Limiter Comparison

[![CI](https://github.com/katerynaivanchuk/rate-limiter-comparison/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/katerynaivanchuk/rate-limiter-comparison/actions/workflows/ci.yml)

A Spring Boot project that implements three rate limiting algorithms behind one interface and compares how they behave on the same traffic.

## Algorithms

All three implement `RateLimiter.checkRequest(String client, long momentMillis)`, which returns a `RateLimitDecision`: whether the request is allowed and, if it is not, how long the client has to wait. `allowRequest` is a default method that returns only the boolean. The time is passed in as a parameter (not read from the clock), so every scenario can be tested deterministically.

| Algorithm | State kept per client |
|---|---|
| Fixed window | window number/start + request counter |
| Sliding window (log) | list of timestamps of allowed requests |
| Token bucket | token count + moment the refill is counted from |

### Design decisions (edge cases)

- **Fixed window:** windows are a fixed grid (0-10 s, 10-20 s, ...). A request exactly at the window end belongs to the next window.
- **Sliding window:** a request made exactly one window length ago still counts. Rejected requests are not recorded.
- **Token bucket:** a new client starts with a full bucket. The refill reference moment advances to the time of the last added token (not to the time of the request), so partial refill time is not lost. When the bucket is full, the reference moment is set to the request time (but never moved backwards).
- **Token bucket, other edge cases found while testing:** the number of refilled tokens is computed in `long` and capped at the capacity before it is cast to `int` (a long pause with a small refill interval would overflow `int`), and it is never negative, so a request carrying an older moment cannot remove tokens.

## Architecture

```
Request -> RateLimitFilter -> RateLimiter (one of three algorithms)
                |                  |
                |  allowed         -> continue to controller (200)
                |  not allowed     -> filter responds 429 + Retry-After
```

- `algorithm` - the three algorithms, the interface and `RateLimitDecision` (no Spring dependencies)
- `web` - controller and filter
- `config` - bean that wires the chosen algorithm

### Retry-After

A rejected request gets `429` with a `Retry-After` header: the number of whole seconds after which the same request would be allowed (rounded up, at least 1). Each algorithm returns a `RateLimitDecision(allowed, retryAfterMillis)`, and the waiting time is calculated inside the same lock that makes the decision, so the number always matches the state the decision was based on. The filter converts milliseconds to seconds.

| Algorithm | How long to wait |
|---|---|
| Fixed window | until the next window starts |
| Sliding window | until the oldest counted request leaves the window |
| Token bucket | until the next token is added |

## Comparison

Limit: 3 requests per 10 s (token bucket: capacity 3, one token per 3 s). Requests at seconds 8, 9, 9.5, 10.5, 11, 12:

| Request at | Fixed window | Sliding window | Token bucket |
|---|---|---|---|
| 8 | allowed | allowed | allowed |
| 9 | allowed | allowed | allowed |
| 9.5 | allowed | allowed | allowed |
| 10.5 | allowed | rejected | rejected |
| 11 | allowed | rejected | allowed |
| 12 | allowed | rejected | rejected |

Fixed window lets 6 requests through in 4 seconds because the counter resets at the window boundary.

### Output of the comparison test

Moments in milliseconds, ✅ allowed, ❌ rejected.

```
token-bucket-limiter:   8000 ✅ 16000 ✅ 17000 ✅ 18000 ✅ 19000 ✅ 20000 ❌
sliding-window-limiter: 8000 ✅ 16000 ✅ 17000 ✅ 18000 ❌ 19000 ✅ 20000 ❌
fixed-window-limiter:   8000 ✅ 16000 ✅ 17000 ✅ 18000 ✅ 19000 ❌ 20000 ✅
-------------------
token-bucket-limiter:   8000 ✅ 9000 ✅ 9500 ✅ 10500 ❌ 11000 ✅ 12000 ❌
sliding-window-limiter: 8000 ✅ 9000 ✅ 9500 ✅ 10500 ❌ 11000 ❌ 12000 ❌
fixed-window-limiter:   8000 ✅ 9000 ✅ 9500 ✅ 10500 ✅ 11000 ✅ 12000 ✅
-------------------
token-bucket-limiter:   1000 ✅ 2000 ✅ 3000 ✅ 4000 ✅ 5000 ❌ 12000 ✅
sliding-window-limiter: 1000 ✅ 2000 ✅ 3000 ✅ 4000 ❌ 5000 ❌ 12000 ✅
fixed-window-limiter:   1000 ✅ 2000 ✅ 3000 ✅ 4000 ❌ 5000 ❌ 12000 ✅
-------------------
token-bucket-limiter:   0 ✅ 0 ✅ 0 ✅ 7000 ✅ 8000 ✅ 8500 ❌ 9000 ✅
sliding-window-limiter: 0 ✅ 0 ✅ 0 ✅ 7000 ❌ 8000 ❌ 8500 ❌ 9000 ❌
fixed-window-limiter:   0 ✅ 0 ✅ 0 ✅ 7000 ❌ 8000 ❌ 8500 ❌ 9000 ❌
-------------------
token-bucket-limiter:   1000 ✅ 100000 ✅ 100000 ✅ 100000 ✅ 100000 ❌
sliding-window-limiter: 1000 ✅ 100000 ✅ 100000 ✅ 100000 ✅ 100000 ❌
fixed-window-limiter:   1000 ✅ 100000 ✅ 100000 ✅ 100000 ✅ 100000 ❌
```

Speed and memory of the algorithms are measured in the [Benchmarks](#benchmarks) section, and the conclusions are at the end.

## Thread safety

Test: 100 threads call `allowRequest` for the same client at the same moment (limit 3), with a fresh limiter in every repetition. Each number below is how many requests were allowed in one repetition. The correct result is never more than 3. The runs before the fix use 20 repetitions, the runs after the fix use 500.

### Before the fix, no artificial delay (all three algorithms)

Code under test: plain `HashMap`, unsynchronised per-client state.

```
fixed-window:   [4, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3]
sliding-window: [3, 3, 3, 10, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3]
token-bucket:   [3, 4, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3]
```

All three break the limit, but only in some repetitions: fixed window allowed 4 requests once, sliding window allowed 10 once, token bucket allowed 4 once (1 of 20 repetitions each). The rest looked correct. This is typical for a race condition: it depends on thread timing, so one green run proves nothing.

An earlier run of the fixed window alone looked similar: `3 3 3 4 3 3 3 3 3 3 3 3 3 3 3 3 3 3 3 3`.

### Before the fix, with `Thread.sleep(1)` between the check and the update

Code under test: the same, plus a temporary `Thread.sleep(1)` inside the fixed window limiter's `allowRequest` to widen the race window, so the bug shows up every time. Every thread passes the check before any of them updates the state.

```
fixed-window: [100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 100]
```

The delay was used only on the fixed window, to illustrate how a wider race window makes the failure deterministic. The other two algorithms were reproduced without any delay (see above).

### After the fix

**What changed**

- `HashMap` was replaced with `ConcurrentHashMap`, and the per-client state is created with `computeIfAbsent`, so concurrent first requests of a new client share one state object.
- Each client's mutable state (window counter, list of timestamps, token count) lives in a small class together with its own `ReentrantLock`. The whole read-check-update sequence runs under that lock, and the lock is released in a `finally` block.
- The check-and-update logic lives inside the state class (for the sliding window, a single `check(moment)` method removes old timestamps, counts, and adds the new one), and the list never leaves that class. The limiter itself only gets or creates the state and delegates to it.
- The state is only touched while holding its lock, so plain fields and an `ArrayList` are enough (no atomic types, no `synchronizedList`).
- A new client starts with an empty state, so its first request goes through the same `check` as every other request (no special case).
- Constructors validate their arguments: the limit and the window length must be greater than 0, otherwise an `IllegalArgumentException` is thrown.

**Why a lock per client**

A single lock around the whole limiter would also be correct, but requests from different clients would wait for each other. With one lock per client, only requests of the same client are serialised, and that is exactly the part that has to be atomic.

**Results**

Same test as before (100 threads, same client, same moment, limit 3), now asserting that **exactly** 3 requests are allowed in every repetition (`allMatch(value -> value == 3)`). Repetitions per algorithm: 500.

```
token-bucket:   [3, 3, 3, 3, 3, 3, 3, 3, 3, 3, ... ]  (3 in every repetition)
fixed-window:   [3, 3, 3, 3, 3, 3, 3, 3, 3, 3, ... ]  (3 in every repetition)
sliding-window: [3, 3, 3, 3, 3, 3, 3, 3, 3, 3, ... ]  (3 in every repetition)
```

All three algorithms allow exactly 3 requests in every repetition: the limit is no longer exceeded (the bug before the fix), and it is not undershot either, which would mean the lock makes the limiter too strict. The concurrency test takes about 5 seconds. The same test also passes for `GlobalLockRateLimiter` wrapped around the lock-free fixed window, which is the global-lock variant used in the benchmarks.

## Benchmarks

Two questions: how fast and how big is each algorithm, and what does thread safety cost? In particular, does one lock per client pay off compared with one lock around everything?

The benchmark code lives in `src/test/java/com/example/ratelimiter/benchmark`. Run the `main` method of `LimiterBenchmark` (speed, JMH) or `MemoryMeasurement` (memory, JOL) from the IDE.

### Variants

| Variant | What it is |
|---|---|
| `plain` | the algorithm with no lock at all (benchmark-only copies, `NoLock...RateLimiter`). Same logic and the same `ConcurrentHashMap`, so only the locking differs. Not correct under concurrency, so it is a reference, not a real option. |
| `per-client-lock` | the production classes: one `ReentrantLock` per client |
| `global-lock` | `GlobalLockRateLimiter`: one `ReentrantLock` around the whole `plain` limiter, so all clients wait for each other |

Both locked variants use `ReentrantLock`, so the comparison is about the **number** of locks and not about the kind of lock. This was a correction: in a first run the global lock used `synchronized`, and with a single client (where both variants have exactly one lock) it was far slower than the per-client lock (about 14k vs 63k ops/ms for the fixed window on 8 threads). The kind of lock matters, so the final runs use the same kind for both.

### Speed (JMH)

- Throughput mode, in **thousands of `checkRequest` calls per millisecond, summed over all threads**. Higher is faster. Settings: 5 warm-up iterations of 1 s, then 10 measurement iterations of 1 s in each of 2 JVM forks, so each number is the mean of 20 iterations.
- Limit: 100 requests per 60 s (token bucket: capacity 100, one token per 600 ms).
- The time is artificial: every thread has its own counter that moves forward 1 ms per call, and clients are visited round-robin.
- Scenarios: 1 client (every thread hits the same client) and 1000 clients; 1 thread and 8 threads.
- Machine: MacBook Air, Apple M4 (4 performance and 6 efficiency cores), 16 GB RAM, macOS 26.5.2, Java: Homebrew OpenJDK 25 (aarch64). It is a laptop with no pinned cores and only 4 performance cores, so 8 threads do not run on 8 equal cores. Read the numbers as the relative order and not as absolute values. The error margin reported by JMH is below 10% of the score in every row.

The rows with 1 client and with 1000 clients do not do the same work, so read them together with the note on the share of allowed requests after the two tables.

**1 thread** (thousands of ops/ms)

| Algorithm | Clients | plain | per-client-lock | global-lock |
|---|---|---|---|---|
| fixed window | 1 | 203.6 | 152.2 | 144.7 |
| fixed window | 1000 | 123.1 | 72.2 | 94.8 |
| sliding window | 1 | 7.4 | 6.6 | 7.7 |
| sliding window | 1000 | 6.2 | 6.2 | 6.2 |
| token bucket | 1 | 157.7 | 141.7 | 136.6 |
| token bucket | 1000 | 113.2 | 74.8 | 90.1 |

**8 threads** (thousands of ops/ms)

| Algorithm | Clients | plain | per-client-lock | global-lock |
|---|---|---|---|---|
| fixed window | 1 | 41.2 | 62.9 | 72.0 |
| fixed window | 1000 | 108.2 | 66.3 | 34.8 |
| sliding window | 1 | crashes | 5.8 | 5.6 |
| sliding window | 1000 | crashes | 16.2 | 5.2 |
| token bucket | 1 | 37.4 | 65.5 | 69.3 |
| token bucket | 1000 | 111.4 | 65.9 | 33.7 |

The `plain` sliding window fails on 8 threads with a `ConcurrentModificationException` (its `ArrayList` of timestamps is changed by several threads at once), so there is no number. The `plain` fixed window and token bucket do not crash, but they count wrongly (see Thread safety), so their speed under contention is not a valid baseline.

**How to read the 1-client and 1000-client rows.** Share of requests that were **allowed** in the single-thread scenarios (the same request pattern as in the benchmark, 1,000,000 calls, measured by `AllowedRatioMeasurement`):

| Algorithm | 1 client | 1000 clients |
|---|---|---|
| fixed window | 0.17% | 100% |
| sliding window | 0.17% | 100% |
| token bucket | 0.18% | 100% |

So the "1 client" rows measure almost only the **rejection** path (a single client sends far more than 100 requests per window), and the "1000 clients" rows measure almost only the **allow** path (each client sends about 60 requests per window). The two paths do different work, so the difference between these rows is not caused by the number of clients alone. The share for 8 threads was not measured.

**Number of clients** (fixed window, 1 thread, thousands of ops/ms). A shorter separate run (`ClientCountExperiment`: 3 warm-up and 5 measurement iterations, 1 fork), done to look into why the per-client lock is slower than the global lock with many clients:

| Clients | per-client-lock | global-lock | per-client-lock vs global-lock |
|---|---|---|---|
| 1 | 150.9 | 145.1 | +4% (within the noise) |
| 10 | 125.5 | 134.4 | -7% |
| 100 | 121.2 | 130.4 | -7% |
| 1000 | 74.1 | 98.7 | -25% |
| 10000 | 67.2 | 80.4 | -16% |

Both variants slow down as the number of clients grows (the global-lock variant from 145k to 80k), and the per-client lock falls behind by about 7% already with 10 clients and by about 25% with 1000. This is consistent with a memory effect: every client has its own state objects, and with a per-client lock also its own lock object, so a call touches more memory that is not in the CPU cache. It is not proven: the gap is not monotonic (16% at 10,000 clients), and the CPU cache counters cannot be read from JMH on this machine. The 1000-client result is reproducible (72.2k vs 94.8k in the main run, 74.1k vs 98.7k here).

**Number of threads** (fixed window, 1 client, thousands of ops/ms). Another short separate run: the same benchmark method with the thread count set from outside (1, 2, 4, 8), 3 warm-up and 5 measurement iterations, 1 fork, done to look into why the lock-free variant is slower than the locked one with 8 threads and one client:

| Threads | plain | per-client-lock |
|---|---|---|
| 1 | 206.1 | 155.5 |
| 2 | 94.9 | 15.6 |
| 4 | 97.3 | 64.1 |
| 8 | 36.8 | 65.4 |

With one client every thread uses the same state, and neither curve is smooth. The lock-free variant loses more than half of its throughput already with 2 threads and about 80% with 8. The per-client lock collapses with 2 threads (probably because the lock is passed back and forth between just two threads) and recovers with 4 and 8. So the lock-free variant is faster than the locked one up to 4 threads and slower at 8, which means the earlier explanation that locks reduce the contention for the same memory does not hold in general. The cause was not determined (possible factors: contention for the same memory, how the lock is handed over between threads, and the mix of fast and efficiency cores in the laptop).

### Memory (JOL)

The size of the whole limiter object graph (`GraphLayout.parseInstance(limiter).totalSize()`), after every client has sent 100 requests (equal to the limit, so the sliding window's list of timestamps is full). The timestamps start at 1,000,000,000 on purpose: small `Long` values come from a shared cache and would make the sliding window look much smaller than it is with real timestamps. The size includes the client id strings, which are the same in all variants.

Bytes per client with 10,000 clients (with 1 client the number is dominated by the fixed overhead of the map):

| Algorithm | plain | per-client-lock | global-lock |
|---|---|---|---|
| fixed window | 134 | 182 | 134 |
| sliding window | 3006 | 3054 | 3006 |
| token bucket | 134 | 182 | 134 |

- A per-client lock adds exactly 48 bytes per client (the `ReentrantLock` and its internal synchronizer).
- The global lock adds a constant 72 bytes for the whole limiter, no matter how many clients there are.
- The sliding window holds up to 100 timestamps per client, each one a separate 24-byte `Long`, so it needs about 22 times more memory per client than the other two, and the size grows with the limit.

## Configuration

The algorithm and its parameters are set in `src/main/resources/application.properties`. They are read at startup, so restart the application after changing them.

| Key | Used by | Meaning | Default |
|---|---|---|---|
| `ratelimiter.algorithm` | all | `fixed-window`, `sliding-window` or `token-bucket` (an unknown value is rejected at startup) | `fixed-window` |
| `ratelimiter.request-limit` | all | maximum number of requests (for the token bucket: the bucket capacity) | `3` |
| `ratelimiter.window-millis` | fixed window, sliding window | window length in milliseconds | `10000` |
| `ratelimiter.millis-per-token` | token bucket | milliseconds between two new tokens | `3000` |

Any value can also be overridden on the command line without editing the file.

## Running

```
./mvnw spring-boot:run          # start the application on http://localhost:8080
./mvnw test                     # run the tests
```

Example with another algorithm and different parameters:

```
./mvnw spring-boot:run -Dspring-boot.run.arguments="--ratelimiter.algorithm=token-bucket --ratelimiter.request-limit=5 --ratelimiter.millis-per-token=3000"
```

Manual check: send several requests in a row and watch the status codes (200, then 429 once the limit is used up). `curl -i` on a rejected request also shows the `Retry-After` header.

```
for i in {1..7}; do curl -s -o /dev/null -w "%{http_code} " http://localhost:8080/hello; done; echo
```

## Tests

```
./mvnw test
```

The workflow in `.github/workflows/ci.yml` runs `./mvnw -B verify` (Java 21, Temurin) on every push and pull request to `main`. The benchmarks (JMH, JOL) are not run in CI: they are not tests, and timings on shared runners would be noisy.

- **Unit tests of the algorithms** (`FixedWindowRateLimiterTest`, `SlidingWindowRateLimiterTest`, `TokenBucketRateLimiterTest`): fully deterministic, because the time is passed to `allowRequest` / `checkRequest` as a parameter. Each scenario (window boundaries, partial token refill, long pauses, the `retryAfterMillis` of rejected requests) is exact.
- **Concurrency test** (`RateLimiterConcurrencyTest`): 100 threads call `allowRequest` for the same client at the same moment, repeated 500 times for each of the three algorithms and for the global-lock wrapper around the lock-free fixed window. It asserts that exactly `limit` requests are allowed every time. Race conditions are non-deterministic, so a single run proves nothing; the test fails on the unsynchronised version.
- **Integration tests** (`FixedWindowIntegrationTest`, `SlidingWindowIntegrationTest`, `TokenBucketIntegrationTest`): Spring Boot with `MockMvc`. The scenarios live in one abstract base class and each subclass only sets the algorithm via properties. They check that the third request gets `429` with an empty body and a `Retry-After` header holding a whole number of seconds, that an allowed request reaches the controller and has no `Retry-After`, that different clients (different IP addresses) do not affect each other, and that the configured algorithm is the one that gets created. The window and the refill interval are set to 5 minutes, so a window boundary cannot fall in the middle of a test, and every test uses its own client address, so the tests do not depend on their order.
- **Configuration tests** (`RateLimiterConfigTest`, `DefaultConfigTest`): an unknown algorithm and invalid parameters are rejected, and the default values from `application.properties` are what the README says.

## Results and conclusions

**Thread safety is not optional.** Without locks all three algorithms exceed the limit under concurrency: the fixed window and the token bucket silently let too many requests through, and the sliding window crashes with a `ConcurrentModificationException` once 8 threads use it.

**Safety costs speed, mostly where the algorithm is cheap.** With one thread, a lock costs roughly 10-41% of the throughput of the fixed window and the token bucket. For the sliding window the difference disappears in the noise, because the work under the lock (scanning the list) is so much larger than the lock itself.

**One lock per client beats one global lock when there are many clients.** With 8 threads and 1000 clients the per-client lock is about 1.9 times faster for the fixed window, 2.0 times for the token bucket and 3.1 times for the sliding window. The more work is done inside the lock, the more a global lock hurts: for the sliding window it is even slower than a single thread (5.2k against 6.2k ops/ms).

**With one very busy client the granularity does not matter.** Both locked variants then have exactly one lock to fight for, and they perform alike (for example 62.9k vs 72.0k for the fixed window). More threads do not help here: 8 threads are slower than 1 thread for every algorithm.

**More threads do not always mean more speed.** The fixed window and the token bucket scale poorly even with 1000 clients (about 72k with one thread against 66k with eight for the per-client lock), because one check is only a few operations. Only the sliding window gains from parallelism: 6.2k with one thread, 16.2k with eight.

**Algorithm cost.** The sliding window is about 20 times slower and uses about 22 times more memory per client than the other two (at a limit of 100; its memory also grows with the limit). The fixed window and the token bucket cost the same in speed and memory.

**Which one to use**

| Algorithm | Fits when | Watch out for |
|---|---|---|
| Fixed window | a cheap, simple limit is enough | up to twice the limit can pass around a window boundary (6 requests in 4 seconds in the example above) |
| Sliding window | the limit must be exact at any moment | much more CPU and memory per client |
| Token bucket | short bursts should be allowed and the rate should stay smooth | the bucket capacity and the refill rate are two parameters to choose |

The per-client lock costs 48 bytes per client in memory, and the global lock practically nothing, but with many clients the per-client lock is the better trade.

## Known limitations

- **The state of a client is never removed.** Memory grows linearly with the number of distinct clients (about 134 bytes per client for the fixed window and the token bucket, about 3 KB for the sliding window at a limit of 100, plus 48 bytes with the per-client lock). A real service would need to evict idle clients.
- **In-memory and single-instance.** Several instances of the application would each have their own counters, so the real limit would be multiplied. Sharing the state would need an external store such as Redis.
- **The benchmark is a simplification.** The time is artificial and each thread has its own clock starting at zero, so with 8 threads the same client receives timestamps from several unsynchronised clocks. The share of allowed requests differs between the scenarios (about 0.2% with one client, 100% with 1000 clients and one thread, see the Speed section) and was not measured for 8 threads, so the thread counts and the client counts are compared in direction only.
- **Single machine.** All numbers come from one laptop. The reason why the per-client lock is slower than the global lock with one thread and many clients is only partly explained (a memory effect is the likely cause, see the Speed section), and the reason why the lock-free variant is slower than the locked ones with 8 threads and one client, and why the per-client lock collapses with 2 threads, was measured (see the Speed section) but not explained.