package ringbuffer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BufferReader}.
 *
 * <p>Covers the core reading protocol, position tracking, missed-item accounting,
 * multi-reader independence, and edge cases such as capacity-1 buffers and
 * late-joining readers.</p>
 *
 * <h2>Testability notes</h2>
 * <ul>
 *   <li>{@code BufferReader} is obtained only via {@link RingBuffer#createReader()};
 *       its package-private constructor is not invoked directly.</li>
 *   <li>{@code read()} returns {@code null} when the buffer is empty.  There is no
 *       checked exception, so callers must guard with {@code hasNext()}.  This
 *       design choice is documented (and tested) rather than changed.</li>
 *   <li>There is no {@code reset()} or {@code seek()} API, so repositioning a reader
 *       cannot be tested.</li>
 *   <li>Thread-safety is <em>not</em> tested — see PR notes in
 *       {@code RingBufferTest}.</li>
 * </ul>
 */
@DisplayName("BufferReader")
class BufferReaderTest {

    // -----------------------------------------------------------------------
    // hasNext()
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("hasNext()")
    class HasNextTests {

        @Test
        @DisplayName("false when buffer is empty")
        void hasNext_falseWhenEmpty() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            BufferReader<String> reader = buf.createReader();
            assertFalse(reader.hasNext());
        }

        @Test
        @DisplayName("true after one write")
        void hasNext_trueAfterWrite() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            BufferReader<String> reader = buf.createReader();
            buf.createWriter().write("x");
            assertTrue(reader.hasNext());
        }

        @Test
        @DisplayName("false after reading all available items")
        void hasNext_falseAfterReadingAll() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();
            writer.write(1);
            writer.write(2);
            reader.read();
            reader.read();
            assertFalse(reader.hasNext());
        }

        @Test
        @DisplayName("becomes true again after a new write")
        void hasNext_trueAgainAfterFurtherWrite() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();
            writer.write(1);
            reader.read();
            assertFalse(reader.hasNext());
            writer.write(2);
            assertTrue(reader.hasNext());
        }
    }

    // -----------------------------------------------------------------------
    // read()
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("read()")
    class ReadTests {

        @Test
        @DisplayName("returns null when buffer is empty")
        void read_returnsNullWhenEmpty() {
            RingBuffer<String> buf = new RingBuffer<>(3);
            BufferReader<String> reader = buf.createReader();
            assertNull(reader.read());
        }

        @Test
        @DisplayName("returns correct single item")
        void read_returnsCorrectSingleItem() {
            RingBuffer<String> buf = new RingBuffer<>(3);
            BufferReader<String> reader = buf.createReader();
            buf.createWriter().write("hello");
            assertEquals("hello", reader.read());
        }

        @Test
        @DisplayName("returns items in FIFO order")
        void read_fifoOrder() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();
            writer.write(10);
            writer.write(20);
            writer.write(30);
            assertEquals(10, reader.read());
            assertEquals(20, reader.read());
            assertEquals(30, reader.read());
        }

        @Test
        @DisplayName("returns null on subsequent call once all items consumed")
        void read_returnsNullAfterAllConsumed() {
            RingBuffer<String> buf = new RingBuffer<>(2);
            BufferReader<String> reader = buf.createReader();
            buf.createWriter().write("only");
            reader.read();
            assertNull(reader.read());
        }

        @Test
        @DisplayName("advances readPosition by 1 per call")
        void read_advancesReadPosition() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();
            writer.write(1);
            writer.write(2);
            assertEquals(0L, reader.getReadPosition());
            reader.read();
            assertEquals(1L, reader.getReadPosition());
            reader.read();
            assertEquals(2L, reader.getReadPosition());
        }

        @Test
        @DisplayName("slow reader: skips to oldest available after overwrite")
        void read_slowReader_skipsToOldestAndRecordsMissed() {
            // capacity=3; write 5 items so oldest available = 5-3 = 2
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferReader<Integer> slow = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();
            writer.write(1);
            writer.write(2);
            writer.write(3);
            writer.write(4); // overwrites 1
            writer.write(5); // overwrites 2

            // slow now reads: oldest available = 2, so reads items at positions 2,3,4
            Integer first = slow.read();
            assertNotNull(first);
            // Items 1 and 2 (positions 0 and 1) were overwritten → 2 missed
            assertEquals(2L, slow.getMissedItems());
        }

        @Test
        @DisplayName("slow reader: skipped items increment missedItems correctly")
        void read_slowReader_correctMissedCount() {
            RingBuffer<Integer> buf = new RingBuffer<>(4);
            BufferReader<Integer> slow = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();

            // Fill buffer completely then add 2 more (overwriting 2 oldest)
            writer.write(1);
            writer.write(2);
            writer.write(3);
            writer.write(4);
            writer.write(5); // overwrites 1
            writer.write(6); // overwrites 2

            // Slow reader reads first available item — must skip 2
            slow.read();
            assertEquals(2L, slow.getMissedItems());
        }

        @Test
        @DisplayName("capacity-1 buffer: reader reads the single overwritten item")
        void read_capacityOneBuffer() {
            RingBuffer<String> buf = new RingBuffer<>(1);
            BufferReader<String> reader = buf.createReader();
            BufferWriter<String> writer = buf.createWriter();
            writer.write("old");
            writer.write("new"); // overwrites "old"
            String item = reader.read();
            assertEquals("new", item);
            assertEquals(1L, reader.getMissedItems()); // "old" was missed
        }
    }

    // -----------------------------------------------------------------------
    // getReadPosition()
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("getReadPosition()")
    class ReadPositionTests {

        @Test
        @DisplayName("starts at 0 when reader created on empty buffer")
        void readPosition_initiallyZero() {
            assertEquals(0L, new RingBuffer<>(5).createReader().getReadPosition());
        }

        @Test
        @DisplayName("starts at writeCount when reader created after writes")
        void readPosition_startsAtWriteCount() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            buf.writeItem("a");
            buf.writeItem("b");
            assertEquals(2L, buf.createReader().getReadPosition());
        }

        @Test
        @DisplayName("advances past skipped items when reader falls behind")
        void readPosition_advancesPastSkippedItems() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();
            // 5 writes into capacity-3 → positions 0,1 overwritten
            for (int i = 1; i <= 5; i++) writer.write(i);
            reader.read(); // triggers skip
            // after skipping 2 and reading the item at position 2: readPosition = 3
            assertEquals(3L, reader.getReadPosition());
        }
    }

    // -----------------------------------------------------------------------
    // getMissedItems()
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("getMissedItems()")
    class MissedItemsTests {

        @Test
        @DisplayName("starts at 0")
        void missedItems_initiallyZero() {
            assertEquals(0L, new RingBuffer<>(5).createReader().getMissedItems());
        }

        @Test
        @DisplayName("stays 0 when reader keeps up")
        void missedItems_zeroWhenReaderKeepsUp() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();
            for (int i = 0; i < 5; i++) {
                writer.write(i);
                reader.read();
            }
            assertEquals(0L, reader.getMissedItems());
        }

        @Test
        @DisplayName("accumulates across multiple read() calls that skip")
        void missedItems_accumulatesAcrossMultipleSkips() {
            RingBuffer<Integer> buf = new RingBuffer<>(2);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();

            // First batch: 3 writes into capacity-2 → reader misses 1
            writer.write(1);
            writer.write(2);
            writer.write(3);
            reader.read(); // skips 1, reads 2, missedItems = 1
            reader.read(); // reads 3

            // Second batch: 3 more writes → reader misses 1 again
            writer.write(4);
            writer.write(5);
            writer.write(6);
            reader.read(); // skips 4, reads 5, missedItems = 2
            reader.read(); // reads 6

            assertEquals(2L, reader.getMissedItems());
        }

        @Test
        @DisplayName("late reader never misses items (starts at future position)")
        void lateReader_missesNoItems() {
            RingBuffer<String> buf = new RingBuffer<>(3);
            BufferWriter<String> writer = buf.createWriter();
            writer.write("past1");
            writer.write("past2");
            BufferReader<String> lateReader = buf.createReader();
            writer.write("future");
            lateReader.read();
            assertEquals(0L, lateReader.getMissedItems());
        }
    }

    // -----------------------------------------------------------------------
    // Multiple readers — independence
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Multiple readers — independence")
    class MultiReaderTests {

        @Test
        @DisplayName("two readers see the same items independently")
        void twoReaders_seeSameItems() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            BufferReader<Integer> r1 = buf.createReader();
            BufferReader<Integer> r2 = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();

            writer.write(10);
            writer.write(20);
            writer.write(30);

            // Drain r1
            assertEquals(10, r1.read());
            assertEquals(20, r1.read());
            assertEquals(30, r1.read());

            // r2 independently reads the same values
            assertEquals(10, r2.read());
            assertEquals(20, r2.read());
            assertEquals(30, r2.read());
        }

        @Test
        @DisplayName("one reader advancing does not affect the other")
        void oneReaderAdvancing_doesNotAffectOther() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            BufferReader<Integer> fast = buf.createReader();
            BufferReader<Integer> slow = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();

            writer.write(1);
            writer.write(2);
            writer.write(3);

            // Drain fast reader completely
            while (fast.hasNext()) fast.read();

            // slow reader still sees all items
            assertEquals(1, slow.read());
            assertEquals(2, slow.read());
            assertEquals(3, slow.read());
        }

        @Test
        @DisplayName("readers have independent missedItems counts")
        void readers_independentMissedItems() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferReader<Integer> fast = buf.createReader();
            BufferReader<Integer> slow = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();

            // Fill
            writer.write(1);
            writer.write(2);
            writer.write(3);
            // Fast keeps up
            while (fast.hasNext()) fast.read();
            // Overflow: overwrite 2 items
            writer.write(4);
            writer.write(5);

            // Fast reads new items — no missed
            while (fast.hasNext()) fast.read();
            assertEquals(0L, fast.getMissedItems());

            // Slow catches up — missed 2
            while (slow.hasNext()) slow.read();
            assertEquals(2L, slow.getMissedItems());
        }

        @Test
        @DisplayName("three readers each read all items independently")
        void threeReaders_allReadIndependently() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            BufferReader<String> r1 = buf.createReader();
            BufferReader<String> r2 = buf.createReader();
            BufferReader<String> r3 = buf.createReader();
            BufferWriter<String> writer = buf.createWriter();

            writer.write("alpha");
            writer.write("beta");

            for (BufferReader<String> r : new BufferReader[]{r1, r2, r3}) {
                assertEquals("alpha", r.read());
                assertEquals("beta",  r.read());
                assertNull(r.read());
            }
        }

        @Test
        @DisplayName("late reader has correct independent start position")
        void lateReader_independentStartPosition() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            BufferReader<String> early = buf.createReader();
            BufferWriter<String> writer = buf.createWriter();

            writer.write("X");
            writer.write("Y");

            // Late reader created after 2 writes
            BufferReader<String> late = buf.createReader();

            writer.write("Z");

            // Early reader sees X, Y, Z
            assertEquals("X", early.read());
            assertEquals("Y", early.read());
            assertEquals("Z", early.read());
            assertFalse(early.hasNext());

            // Late reader sees only Z
            assertEquals("Z", late.read());
            assertFalse(late.hasNext());
        }
    }

    // -----------------------------------------------------------------------
    // Edge cases
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Edge cases")
    class EdgeCaseTests {

        @Test
        @DisplayName("read on empty buffer does not change readPosition")
        void readOnEmpty_doesNotChangePosition() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferReader<Integer> reader = buf.createReader();
            reader.read(); // no-op
            assertEquals(0L, reader.getReadPosition());
        }

        @Test
        @DisplayName("reader created on full buffer still reads all retained items")
        void readerOnFullBuffer_readsAllRetainedItems() {
            // Pre-fill buffer so it wraps
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferWriter<Integer> writer = buf.createWriter();
            writer.write(1);
            writer.write(2);
            writer.write(3);
            // Buffer is full (positions 0,1,2); create reader at position 3
            BufferReader<Integer> reader = buf.createReader();
            // Nothing to read yet — reader starts after all writes
            assertFalse(reader.hasNext());
            writer.write(4); // position 3, slot 0
            assertTrue(reader.hasNext());
            assertEquals(4, reader.read());
        }

        @Test
        @DisplayName("reading after the buffer has wrapped multiple times")
        void read_afterMultipleWraps() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();

            // Write 9 items (3 full wraps)
            for (int i = 1; i <= 9; i++) writer.write(i);

            // Oldest available = 9 - 3 = 6; reader missed 6 items
            int first = reader.read();
            assertEquals(6L, reader.getMissedItems());
            // Items at positions 6, 7, 8 are 7, 8, 9
            assertTrue(first >= 7 && first <= 9,
                    "Expected one of the last 3 items, got: " + first);
        }

        @Test
        @DisplayName("buffer with capacity 1 — writer and reader")
        void capacityOneBuffer_writerAndReader() {
            RingBuffer<String> buf = new RingBuffer<>(1);
            BufferWriter<String> writer = buf.createWriter();
            BufferReader<String> reader = buf.createReader();

            writer.write("A");
            assertEquals("A", reader.read());
            assertNull(reader.read());

            writer.write("B");
            assertEquals("B", reader.read());
        }

        @Test
        @DisplayName("large number of sequential reads does not lose items")
        void largeSequentialReads_noLoss() {
            int capacity = 100;
            RingBuffer<Integer> buf = new RingBuffer<>(capacity);
            BufferReader<Integer> reader = buf.createReader();
            BufferWriter<Integer> writer = buf.createWriter();

            for (int i = 0; i < capacity; i++) writer.write(i);
            for (int i = 0; i < capacity; i++) {
                assertEquals(i, reader.read(), "Mismatch at index " + i);
            }
            assertEquals(0L, reader.getMissedItems());
        }
    }
}
