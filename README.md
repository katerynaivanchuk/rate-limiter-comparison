# Rate Limiter Comparison

A Spring Boot project that implements three rate limiting algorithms behind one interface and compares how they behave on the same traffic.

> Draft. Sections marked TODO are for results and conclusions that are still to be written.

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

TODO: memory comparison, measured numbers, conclusions about when each algorithm fits.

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

All three algorithms allow exactly 3 requests in every repetition: the limit is no longer exceeded (the bug before the fix), and it is not undershot either, which would mean the lock makes the limiter too strict. The concurrency test takes about 5 seconds.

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

- **Unit tests of the algorithms** (`FixedWindowRateLimiterTest`, `SlidingWindowRateLimiterTest`, `TokenBucketRateLimiterTest`): fully deterministic, because the time is passed to `allowRequest` / `checkRequest` as a parameter. Each scenario (window boundaries, partial token refill, long pauses, the `retryAfterMillis` of rejected requests) is exact.
- **Concurrency test** (`RateLimiterConcurrencyTest`): 100 threads call `allowRequest` for the same client at the same moment, repeated 500 times for each of the three algorithms. It asserts that exactly `limit` requests are allowed every time. Race conditions are non-deterministic, so a single run proves nothing; the test fails on the unsynchronised version.
- **Integration tests** (`FixedWindowIntegrationTest`, `SlidingWindowIntegrationTest`, `TokenBucketIntegrationTest`): Spring Boot with `MockMvc`. The scenarios live in one abstract base class and each subclass only sets the algorithm via properties. They check that the third request gets `429` with an empty body and a `Retry-After` header holding a whole number of seconds, that an allowed request reaches the controller and has no `Retry-After`, that different clients (different IP addresses) do not affect each other, and that the configured algorithm is the one that gets created. The window and the refill interval are set to 5 minutes, so a window boundary cannot fall in the middle of a test, and every test uses its own client address, so the tests do not depend on their order.
- **Configuration tests** (`RateLimiterConfigTest`, `DefaultConfigTest`): an unknown algorithm and invalid parameters are rejected, and the default values from `application.properties` are what the README says.
## Results and conclusions

TODO
 