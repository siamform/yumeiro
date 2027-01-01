# :core-common

Responsibility: small shared helpers every layer may use, with no Android calls and no feature knowledge.
- `RegexCache`: patterns that depend on a runtime value, compiled once per value in a bounded LRU (128).
- `event.EventBus` (restructure P2-1): the typed bus features use to tell each other something changed
  (rebuild ADR-0001 §1: features never call each other).

API:
- `RegexCache.get(pattern, options)`, `RegexCache.clear()`, `RegexCache.size()`.
- `interface YuEvent`: the marker every event class implements. Event classes are immutable and live in the
  contract of the feature that publishes them.
- `EventBus(bufferCapacity = 64)`: `publish(event)`, `events<T>(): Flow<T>`, `all: SharedFlow<YuEvent>`,
  `subscriberCount`.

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
capacity check.

Rules: pure Kotlin/JVM, no Android calls, no dependency on `:app` or any feature, and no
`"dev.asfakul.yumeiro.…"` strings in main sources (scripts/ci/module_rules.sh).
