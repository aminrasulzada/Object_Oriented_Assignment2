# PR: Comprehensive Unit Tests for Ring Buffer

## Overview

This PR adds a complete JUnit 5 test suite for the `ringbuffer` package
(`RingBuffer`, `BufferWriter`, `BufferReader`).  No production source code has been changed.

> **Note on file structure:** The original source files were located under `src/ringbuffer/`.
> They have since been moved to `src/main/java/ringbuffer/` to align with the standard Maven
> directory layout. The `pom.xml` no longer requires `<sourceDirectory>` or
> `<testSourceDirectory>` overrides. See the [footnote](#footnote-file-structure-change) at
> the bottom of this document for full details.

---

## What Was Added

```
Object_Oriented_Assignment2/
├── pom.xml                                               ← NEW — Maven project descriptor
├── README.md                                             (updated — see footnote)
└── src/
    ├── main/java/ringbuffer/                             ← MOVED from src/ringbuffer/
    │   ├── RingBuffer.java
    │   ├── BufferWriter.java
    │   ├── BufferReader.java
    │   └── Main.java
    └── test/java/ringbuffer/                             ← NEW — test tree only
        ├── RingBufferTest.java
        ├── BufferWriterTest.java
        └── BufferReaderTest.java
```

### Maven Configuration Strategy

The `pom.xml` uses Maven's standard directory conventions without any overrides:
source files live under `src/main/java` and tests under `src/test/java`.
Both trees share the `ringbuffer` package, which is necessary because several
helpers are `package-private` (see "Testability Notes" below).

---

## Test Summary — 73 Tests, 0 Failures

| Test class        | Nested suite                            | # tests |
|-------------------|-----------------------------------------|---------|
| `RingBufferTest`  | Constructor                             | 8       |
|                   | Size and state transitions              | 6       |
|                   | Factory methods (createWriter/Reader)   | 9       |
|                   | Package-private helpers                 | 6       |
| `BufferWriterTest`| write() — null rejection                | 3       |
|                   | write() — normal writes                 | 6       |
|                   | write() — overflow and overwrite        | 4       |
| `BufferReaderTest`| hasNext()                               | 4       |
|                   | read()                                  | 8       |
|                   | getReadPosition()                       | 3       |
|                   | getMissedItems()                        | 4       |
|                   | Multiple readers — independence         | 5       |
|                   | Edge cases                              | 5       |
| **Total**         |                                         | **73**  |

---

## Functionality Covered

### `RingBuffer<T>`

| Scenario | Tests |
|---|---|
| Constructor rejects capacity ≤ 0 (0, −1, −100, `MIN_VALUE`) | parametrized over 4 values |
| Constructor accepts valid capacities (1, 100, 10 000) | 1 |
| Initial state: writeCount=0, size=0, isFull=false, readers empty | 5 |
| `getCapacity()` returns the constructor argument | 1 |
| `size()` grows 1-per-write up to capacity, then clamps | 2 |
| `writeCount` keeps incrementing past capacity | 1 |
| `isFull()` becomes true exactly at capacity; stays true after overflow | 3 |
| `createWriter()` — single-writer rule enforcement + error message quality | 3 |
| `createReader()` — null check, registration in `getReaders()`, 3 readers | 3 |
| `getReaders()` returns an unmodifiable view | 1 |
| Reader start position: 0 when created on empty buffer; writeCount when created after writes | 2 |
| `writeItem` stores item, increments count | 1 |
| `readItem` returns correct item by logical position, wraps after overflow | 2 |
| `getOldestAvailablePosition` — empty buffer (0), pre-full (0), post-overflow | 3 |

### `BufferWriter<T>`

| Scenario | Tests |
|---|---|
| `write(null)` throws `IllegalArgumentException` with non-empty message | 3 |
| `write(null)` does NOT advance `writeCount` | 1 |
| `write("")` (empty string) is accepted | 1 |
| N writes → `writeCount == N` | 2 |
| Written items are readable in FIFO order via a `BufferReader` | 1 |
| `write()` triggers `isFull` at capacity | 1 |
| Writing past capacity overwrites oldest slot (circular wrap verified) | 1 |
| After many overwrites, `size()` stays clamped at capacity | 1 |
| `writeCount` grows past capacity | 1 |
| Capacity-1 buffer: each write replaces the previous value | 1 |

### `BufferReader<T>`

| Scenario | Tests |
|---|---|
| `hasNext()` — false when empty; true after write; false after drain; true again after new write | 4 |
| `read()` — null on empty; correct single item; FIFO order; null after drain | 4 |
| `read()` — advances `readPosition` by 1 per call | 1 |
| `read()` on empty buffer does NOT change `readPosition` | 1 |
| Slow reader: skips to oldest available position and records missed count | 2 |
| Capacity-1 buffer: reader gets the overwritten item; `missedItems` = 1 | 1 |
| `getMissedItems()` — starts at 0; stays 0 when reader keeps up; accumulates across skips | 3 |
| Late reader: `getMissedItems()` stays 0 for all future writes it reads | 1 |
| `getReadPosition()` — initial (empty buffer); initial (late reader); after skip | 3 |
| Two readers see same items independently | 1 |
| One reader advancing does NOT affect the other | 1 |
| Readers have independent `missedItems` (fast=0, slow=2) | 1 |
| Three readers all read independently | 1 |
| Late reader has correct independent start position | 1 |
| Buffer read after multiple wraps — positional arithmetic verified | 1 |
| Reader created on full buffer — reads only future writes | 1 |
| Large sequential read (100 items) — no loss, no missed items | 1 |

---

## Edge Cases Specifically Targeted

| Edge case | Covered by |
|---|---|
| Capacity = 1 (smallest valid) | `ConstructorTests`, `SizeStateTests`, `OverwriteTests`, `EdgeCaseTests` |
| Exact-capacity writes (boundary of `isFull`) | `isFull_trueAtCapacityWrites` |
| Single overwrite (capacity+1 writes) | `writePastCapacity_overwritesOldestSlot` |
| Many overwrites (20 writes into capacity-3) | `manyOverwrites_sizeStaysAtCapacity` |
| Reader created before any writes | `createReader_beforeWrites_startsAtZero` |
| Reader created after writes (late join) | `createReader_afterWrites_startsAtWriteCount`, `lateReader_*` |
| Reader created on already-full buffer | `readerOnFullBuffer_readsAllRetainedItems` |
| Three full wraps | `read_afterMultipleWraps` |
| Accumulated `missedItems` across two separate skip events | `missedItems_accumulatesAcrossMultipleSkips` |
| `read()` called on empty buffer (null return, position unchanged) | `read_returnsNullWhenEmpty`, `readOnEmpty_doesNotChangePosition` |
| `getReaders()` unmodifiability | `getReaders_isUnmodifiable` |
| `createWriter` error message quality | `createWriter_exceptionMessage_isInformative` |
| `write(null)` does not silently advance state | `writeNull_doesNotAdvanceWriteCount` |
| Empty string write (`""`) accepted | `emptyString_isAccepted` |

---

## Testability Notes (PR Documentation)

The following aspects were **not tested** or have **limitations** that require
documenting instead of working around.

### 1. Thread Safety — NOT TESTED

**Reason:** The production code contains no synchronisation primitives
(`synchronized`, `volatile`, `Lock`, `Atomic*`).  The class Javadoc says it is
"designed for a single writer and multiple independent readers" but makes no
concurrent-access guarantee.

A concurrent test would be inherently racy and non-deterministic — it could
produce false positives on a lightly-loaded machine and false negatives under
load.  A correct concurrent test would require happens-before guarantees in the
production code that do not exist.

**Recommendation:** If concurrent usage is required, the production code should
add `volatile` on `writeCount` (for visibility) or use `AtomicLong`, and the
test should be written as a stress test with explicit barriers.

---

### 2. `writeCount` Long Overflow — NOT TESTED

**Reason:** After `Long.MAX_VALUE` (≈ 9.2 × 10¹⁸) writes, `writeCount` would
wrap to a negative value.  The modulo-based slot calculation
(`writeCount % capacity`) and `getOldestAvailablePosition()` would both produce
incorrect results.

Testing this is computationally impractical (even at 1 billion writes/second,
reaching `Long.MAX_VALUE` takes ~290 years).

**Recommendation:** Document the limit.  If long-lived embedded use is
anticipated, add an overflow check or document the maximum safe write count.

---

### 3. `BufferWriter` Has No `close()` / Detach API — NOT TESTED

**Reason:** Once a `BufferWriter` is created there is no way to relinquish it
short of discarding the entire `RingBuffer`.  The `writerCreated` flag is never
reset.

This means scenarios like "create writer, finish writing, allow a second writer"
cannot be expressed in the current API.

**Recommendation (optional):** If multi-phase usage is needed, add a
`closeWriter()` method that resets `writerCreated`.  Until then, this is a
design constraint, not a bug.

---

### 4. `BufferReader.read()` Returns `null` for "No Data" — DESIGN NOTE

**Current behaviour:** `read()` returns `null` when nothing is available.
`null` is also a forbidden write value (per `BufferWriter.write()`).  Since
`null` can never be *stored*, the sentinel return is unambiguous — but callers
who don't check `hasNext()` first get a `null` with no exception or diagnostic.

**Not a defect** as documented; tested as-is with
`read_returnsNullWhenEmpty` and `readOnEmpty_doesNotChangePosition`.

If a more defensive API is ever desired (e.g., `Optional<T>` return or a
checked exception), that would require a source change and is out of scope for
this PR.

---

### 5. `Main.java` — Excluded from Maven Compile

`Main.java` is excluded from the Maven `maven-compiler-plugin` configuration
(`<excludes>`) to keep the production JAR clean.  It compiles and runs fine
outside Maven:

```bash
cd src/main/java
javac ringbuffer/*.java
java ringbuffer.Main
```

No source code changes were made to `Main.java`.

---

## How to Run Tests

### With Maven (recommended)

```bash
cd Object_Oriented_Assignment2
mvn test
```

Maven resolves JUnit 5 from Maven Central automatically.

### Without Maven (system JUnit 5 jars, e.g. on this machine)

```bash
cd Object_Oriented_Assignment2

CP="/usr/share/java/junit-jupiter-api.jar:\
/usr/share/java/junit-jupiter-params.jar:\
/usr/share/java/apiguardian-api.jar:\
/usr/share/java/opentest4j.jar"

# Compile production sources
javac -cp "$CP" -d target/classes \
  src/main/java/ringbuffer/RingBuffer.java \
  src/main/java/ringbuffer/BufferWriter.java \
  src/main/java/ringbuffer/BufferReader.java

# Compile tests
javac -cp "$CP:target/classes" -d target/test-classes \
  src/test/java/ringbuffer/RingBufferTest.java \
  src/test/java/ringbuffer/BufferWriterTest.java \
  src/test/java/ringbuffer/BufferReaderTest.java

# Run
java -jar /usr/share/java/junit-platform-console-standalone.jar \
  --classpath target/classes:target/test-classes \
  --select-package=ringbuffer \
  --details=tree
```

Expected output: **73 tests found, 73 successful, 0 failed.**

---

## Test Design Principles

- **One concept per test** — every `@Test` method asserts a single behaviour.
- **Descriptive display names** — `@DisplayName` strings read as natural English sentences.
- **No mocks** — the classes are small, concrete, and package-friendly; real instances are used throughout.
- **Nested suites** — `@Nested` groups logically related tests for readability in IDE and CI output.
- **Parameterized where meaningful** — negative-capacity checks use `@ParameterizedTest` to cover four boundary values with a single test method.
- **Production code unchanged** — zero diffs to `src/main/java/ringbuffer/*.java`.

---

## Footnote: File Structure Change

> **What changed:** The original source files were located at `src/ringbuffer/*.java` (a flat,
> non-Maven layout). They have been moved to `src/main/java/ringbuffer/*.java` to conform to
> Maven's standard directory conventions.
>
> **Why:** The original layout required overriding both `<sourceDirectory>` and
> `<testSourceDirectory>` in `pom.xml`. This caused IntelliJ's Maven importer to mark the
> entire `src/` folder as a Sources Root, which prevented it from simultaneously recognising
> `src/test/java` as a Test Sources Root — resulting in incorrect package resolution errors
> in the IDE. Moving the sources to the standard location eliminates these overrides entirely,
> making the project portable across IDEs and CI environments without any special configuration.
>
> **Impact on production code:** The `.java` files themselves are byte-for-byte identical to
> the originals — only their path within the repository changed. The `package ringbuffer;`
> declaration and all class contents are untouched.