# Ring Buffer — Multiple Readers, Single Writer

## Project Overview

This project implements a **generic Ring Buffer** (circular buffer) in Java that supports a **single writer** and **multiple independent readers**.

The buffer has a fixed capacity `N`. When the buffer is full, the writer **overwrites** the oldest data. Each reader maintains its own reading position and progresses through the buffer independently — one reader's activity never affects another. If a reader falls behind and the writer overwrites unread data, the reader detects and reports the number of **missed items**.

---

## Design — Class Responsibilities

| Class | Responsibility |
|---|---|
| `RingBuffer<T>` | Core data structure. Owns the circular array, tracks the total write count, and provides factory methods (`createWriter()`, `createReader()`) to enforce the single-writer / multiple-reader contract. Exposes package-private helpers for reading and writing at logical positions. |
| `BufferWriter<T>` | Encapsulates **write** access. Obtained via `RingBuffer.createWriter()` (only one allowed). Delegates the actual storage to `RingBuffer.writeItem()`. |
| `BufferReader<T>` | Encapsulates **read** access. Each instance holds its own `readPosition` and a `missedItems` counter. On every `read()`, it checks whether its position is still valid; if not, it fast-forwards and records the gap. |
| `Main` | Demo / test driver. Runs four scenarios that exercise normal reading, overwrite detection, late-joining readers, and single-writer enforcement. |

### Key Design Decisions

* **Factory methods** on `RingBuffer` ensure only one writer can exist, and every reader is registered with the buffer.
* **Logical positions** (`long writeCount` / `long readPosition`) are used instead of raw array indices. The array index is derived as `position % capacity`. This avoids ambiguity when the buffer wraps.
* **Package-private** write/read helpers prevent external code from bypassing the `BufferWriter` / `BufferReader` API.
* **No item removal** — reading does not modify the buffer, so multiple readers can consume the same data.

---

## UML Class Diagram

```
┌────────────────────────────────────────┐
│            RingBuffer<T>               │
├────────────────────────────────────────┤
│ - buffer: Object[]                     │
│ - capacity: int                        │
│ - writeCount: long                     │
│ - writerCreated: boolean               │
│ - readers: List<BufferReader<T>>       │
├────────────────────────────────────────┤
│ + RingBuffer(capacity: int)            │
│ + getCapacity(): int                   │
│ + getWriteCount(): long                │
│ + size(): int                          │
│ + isFull(): boolean                    │
│ + getReaders(): List<BufferReader<T>>  │
│ + createWriter(): BufferWriter<T>      │
│ + createReader(): BufferReader<T>      │
│ ~ writeItem(item: T): void             │
│ ~ readItem(position: long): T          │
│ ~ getOldestAvailablePosition(): long   │
└────────────────────────────────────────┘
          ▲                    ▲
          │                    │
     uses │                    │ uses
          │                    │
┌─────────────────────┐  ┌────────────────────────┐
│  BufferWriter<T>     │  │   BufferReader<T>       │
├─────────────────────┤  ├────────────────────────┤
│ - buffer: RingBuffer │  │ - buffer: RingBuffer    │
│                      │  │ - readPosition: long    │
│                      │  │ - missedItems: long     │
├─────────────────────┤  ├────────────────────────┤
│ + write(item: T)     │  │ + hasNext(): boolean    │
│                      │  │ + read(): T             │
│                      │  │ + getReadPosition(): long│
│                      │  │ + getMissedItems(): long │
└─────────────────────┘  └────────────────────────┘
```

**Relationships:**
- `RingBuffer` **creates** `BufferWriter` (0..1) and `BufferReader` (0..*)
- `BufferWriter` **depends on** `RingBuffer` (calls `writeItem`)
- `BufferReader` **depends on** `RingBuffer` (calls `readItem`, `getWriteCount`, `getOldestAvailablePosition`)

---

## UML Sequence Diagram — `write()`

```
 Client           BufferWriter          RingBuffer
   │                   │                     │
   │  write(item)      │                     │
   │──────────────────>│                     │
   │                   │  writeItem(item)    │
   │                   │────────────────────>│
   │                   │                     │── index = writeCount % capacity
   │                   │                     │── buffer[index] = item
   │                   │                     │── writeCount++
   │                   │       done          │
   │                   │<────────────────────│
   │       done        │                     │
   │<──────────────────│                     │
```

1. The client calls `writer.write(item)`.
2. `BufferWriter` validates the item (non-null) and delegates to `RingBuffer.writeItem(item)`.
3. `RingBuffer` computes the array index as `writeCount % capacity`, stores the item, and increments `writeCount`.
4. If the buffer was full, the oldest slot is silently overwritten.

---

## UML Sequence Diagram — `read()`

```
 Client           BufferReader          RingBuffer
   │                   │                     │
   │  read()           │                     │
   │──────────────────>│                     │
   │                   │  getWriteCount()    │
   │                   │────────────────────>│
   │                   │  writeCount         │
   │                   │<────────────────────│
   │                   │                     │
   │                   │── if readPosition >= writeCount → return null
   │                   │                     │
   │                   │  getOldestAvailable │
   │                   │  Position()         │
   │                   │────────────────────>│
   │                   │  oldestPos          │
   │                   │<────────────────────│
   │                   │                     │
   │                   │── if readPosition < oldestPos:
   │                   │──   missedItems += (oldestPos - readPosition)
   │                   │──   readPosition = oldestPos
   │                   │                     │
   │                   │  readItem(readPos)  │
   │                   │────────────────────>│
   │                   │  item               │
   │                   │<────────────────────│
   │                   │                     │
   │                   │── readPosition++    │
   │   item            │                     │
   │<──────────────────│                     │
```

1. The client calls `reader.read()`.
2. `BufferReader` calls `getWriteCount()` to check if data is available. If not, returns `null`.
3. It calls `getOldestAvailablePosition()` to see if its current position is still valid.
4. If the position was overwritten, the reader fast-forwards and records missed items.
5. It calls `readItem(readPosition)` to fetch the item from the buffer.
6. `readPosition` is incremented and the item is returned.

---

## How to Compile and Run

### Prerequisites
- **Java 8** or higher (JDK)

### Compile

```bash
cd src/main/java
javac ringbuffer/*.java
```

### Run the Demo

```bash
cd src/main/java
java ringbuffer.Main
```

### Expected Output

The demo runs four scenarios:

1. **Two readers both keep up** — both read all items, no missed data.
2. **Slow reader misses data** — a fast reader stays current while a slow reader misses overwritten items.
3. **Late-joining reader** — a reader created after some writes only sees future items.
4. **Single-writer enforcement** — attempting to create a second writer throws an exception.

---

## Project Structure

```
├── README.md
├── pom.xml
└── src/
    ├── main/java/ringbuffer/
    │   ├── RingBuffer.java      # Core circular buffer
    │   ├── BufferWriter.java    # Single writer
    │   ├── BufferReader.java    # Independent reader
    │   └── Main.java            # Demo / test driver
    └── test/java/ringbuffer/
        ├── RingBufferTest.java
        ├── BufferWriterTest.java
        └── BufferReaderTest.java
```

---

## Note: Source File Location

> The original submission placed source files directly under `src/ringbuffer/`.
> They have been moved to `src/main/java/ringbuffer/` to follow the standard Maven
> directory layout. The `.java` files themselves are unchanged — only their path
> within the project has changed. See `PR_PLAN.md` for full details.