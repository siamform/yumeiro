# :core-common

Responsibility: small shared helpers every layer may use, with no Android calls and no feature knowledge.
- `RegexCache`: patterns that depend on a runtime value, compiled once per value in a bounded LRU (128).
- `event.EventBus` (restructure P2-1): the typed bus features use to tell each other something changed
  (rebuild ADR-0001 §1: features never call each other).
- `text.PatternWarmup` (restructure P2-3): the pattern warm-up registry. Each package (later each module) registers a
  `PatternHolders` list of its classes whose static initialiser compiles patterns, and the app runs it off the main thread.

API:
- `RegexCache.get(pattern, options)`, `RegexCache.clear()`, `RegexCache.size()`.
- `interface YuEvent`: the marker every event class implements. Event classes are immutable and live in the
  contract of the feature that publishes them.
- `EventBus(bufferCapacity = 64)`: `publish(event)`, `events<T>(): Flow<T>`, `all: SharedFlow<YuEvent>`,
  `subscriberCount`.
- `interface PatternHolders { owner; classNames }`. `PatternWarmup`: `register(holders)`, `owners()`, `classNames()`,
  `run(loader): Report` (`initialized`, `missing`, `failed`, `clean`).

PatternWarmup semantics (the contract):
- `register` is idempotent by owner: registering an owner again replaces its list in place.
- `classNames()` follows registration order, and each name appears once.
- `run` initialises every class with `Class.forName(name, true, loader)`, guarded per class. A name that is not found
  goes to `missing`, and an initialiser that throws goes to `failed`. Neither stops the rest.
- The names are strings, so a minified app must keep them: the app's `proguard-pattern-holders.pro` has a `-keepnames`
  line per name, and `PatternHoldersTest` keeps it in step (BUG-008).

EventBus semantics (the contract):
- Fire and forget: `publish` never suspends, blocks or throws, so it is safe from any thread, including main.
- No replay: only subscribers collecting at the moment of `publish` get the event. Events are signals, not
  state. State stays in the owning feature's `StateFlow`.
- Bounded: a slow subscriber never holds up the publisher. Beyond `bufferCapacity` waiting events, the oldest
  is dropped, so handlers must be idempotent ("refresh", not "add 1").
- Typed: `events<T>()` delivers only `T` (and its subtypes), in publish order.

Dependencies: `kotlinx-coroutines-core` as `api` (the Flow types are part of the public API).

Tests: `./gradlew :core-common:test` (in CI "Unit tests (restructure core modules)"). `EventBusTest` covers
delivery order, type filtering, subtypes, no replay, fan-out, the slow-subscriber/drop-oldest case, publishing from many threads and the
capacity check. `PatternWarmupTest` covers order, replace-in-place, distinct names, the blank owner, and found, missing
and failing classes.

Rules: pure Kotlin/JVM, no Android calls, no dependency on `:app` or any feature, and no
`"dev.asfakul.yumeiro.…"` strings in main sources (scripts/ci/module_rules.sh).
