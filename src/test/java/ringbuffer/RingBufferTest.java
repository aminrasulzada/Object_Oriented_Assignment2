package ringbuffer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link RingBuffer}.
 *
 * <p>Tests are organized into four nested suites:
 * <ol>
 *   <li>Constructor / Initialization</li>
 *   <li>Size / State queries after writes</li>
 *   <li>Factory method contracts (createWriter / createReader)</li>
 *   <li>Package-private helpers (writeItem / readItem / getOldestAvailablePosition)</li>
 * </ol>
 *
 * <h2>Testability notes</h2>
 * <ul>
 *   <li>{@code writeItem}, {@code readItem}, and {@code getOldestAvailablePosition} are
 *       package-private. Because this test class is in the same package they are directly
 *       accessible and are tested here alongside the public API.</li>
 *   <li>Thread-safety is <em>not tested</em>: the production code contains no
 *       synchronisation, and the Javadoc does not promise concurrent correctness.
 *       Any concurrent-access test would be inherently racy.  This is documented in
 *       the PR instead.</li>
 *   <li>{@code writeCount} long-overflow (after {@link Long#MAX_VALUE} writes) is not
 *       tested — it is computationally impractical to exercise.</li>
 * </ul>
 */
@DisplayName("RingBuffer")
class RingBufferTest {

    // -----------------------------------------------------------------------
    // 1. Constructor / Initialisation
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Constructor")
    class ConstructorTests {

        @Test
        @DisplayName("valid capacity — object created without error")
        void validCapacity_createsInstance() {
            assertDoesNotThrow(() -> new RingBuffer<>(1));
            assertDoesNotThrow(() -> new RingBuffer<>(100));
            assertDoesNotThrow(() -> new RingBuffer<>(10_000));
        }

        @ParameterizedTest(name = "capacity={0} → IllegalArgumentException")
        @ValueSource(ints = {0, -1, -100, Integer.MIN_VALUE})
        @DisplayName("non-positive capacity — throws IllegalArgumentException")
        void nonPositiveCapacity_throwsIllegalArgumentException(int capacity) {
            assertThrows(IllegalArgumentException.class,
                    () -> new RingBuffer<>(capacity));
        }

        @Test
        @DisplayName("initial getCapacity() matches constructor argument")
        void initialCapacity_matchesArgument() {
            RingBuffer<String> buf = new RingBuffer<>(7);
            assertEquals(7, buf.getCapacity());
        }

        @Test
        @DisplayName("initial writeCount is 0")
        void initialWriteCount_isZero() {
            assertEquals(0L, new RingBuffer<>(5).getWriteCount());
        }

        @Test
        @DisplayName("initial size is 0")
        void initialSize_isZero() {
            assertEquals(0, new RingBuffer<>(5).size());
        }

        @Test
        @DisplayName("initial isFull is false")
        void initialIsFull_isFalse() {
            assertFalse(new RingBuffer<>(5).isFull());
        }

        @Test
        @DisplayName("initial reader list is empty")
        void initialReaders_isEmpty() {
            assertTrue(new RingBuffer<>(5).getReaders().isEmpty());
        }
    }

    // -----------------------------------------------------------------------
    // 2. Size / State queries after writes
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Size and state transitions")
    class SizeStateTests {

        @Test
        @DisplayName("size grows with each write up to capacity")
        void size_growsUpToCapacity() {
            RingBuffer<Integer> buf = new RingBuffer<>(4);
            for (int i = 1; i <= 4; i++) {
                buf.writeItem(i);
                assertEquals(i, buf.size());
            }
        }

        @Test
        @DisplayName("size stays at capacity when buffer overflows")
        void size_clampedAtCapacityAfterOverflow() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            for (int i = 0; i < 10; i++) {
                buf.writeItem(i);
            }
            assertEquals(3, buf.size());
        }

        @Test
        @DisplayName("writeCount keeps incrementing past capacity")
        void writeCount_continuouslyIncrements() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            for (int i = 0; i < 9; i++) {
                buf.writeItem(i);
            }
            assertEquals(9L, buf.getWriteCount());
        }

        @Test
        @DisplayName("isFull becomes true exactly at capacity writes")
        void isFull_trueAtCapacityWrites() {
            RingBuffer<String> buf = new RingBuffer<>(3);
            assertFalse(buf.isFull());
            buf.writeItem("a");
            assertFalse(buf.isFull());
            buf.writeItem("b");
            assertFalse(buf.isFull());
            buf.writeItem("c");
            assertTrue(buf.isFull());
        }

        @Test
        @DisplayName("isFull remains true after further writes")
        void isFull_remainsTrueAfterMoreWrites() {
            RingBuffer<String> buf = new RingBuffer<>(2);
            buf.writeItem("x");
            buf.writeItem("y");
            buf.writeItem("z"); // overflow write
            assertTrue(buf.isFull());
        }

        @Test
        @DisplayName("capacity-1 buffer: isFull is false")
        void capacityOne_isFullOnFirstWrite() {
            RingBuffer<Integer> buf = new RingBuffer<>(1);
            assertFalse(buf.isFull());
            buf.writeItem(42);
            assertTrue(buf.isFull());
        }
    }

    // -----------------------------------------------------------------------
    // 3. Factory methods
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Factory methods — createWriter / createReader")
    class FactoryTests {

        @Test
        @DisplayName("createWriter returns non-null writer")
        void createWriter_returnsNonNull() {
            assertNotNull(new RingBuffer<>(5).createWriter());
        }

        @Test
        @DisplayName("createWriter twice on same buffer throws IllegalStateException")
        void createWriter_twice_throwsIllegalStateException() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            buf.createWriter();
            assertThrows(IllegalStateException.class, buf::createWriter);
        }

        @Test
        @DisplayName("createWriter exception message is informative")
        void createWriter_exceptionMessage_isInformative() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            buf.createWriter();
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    buf::createWriter);
            assertNotNull(ex.getMessage());
            assertFalse(ex.getMessage().isBlank());
        }

        @Test
        @DisplayName("createReader returns non-null reader")
        void createReader_returnsNonNull() {
            assertNotNull(new RingBuffer<>(5).createReader());
        }

        @Test
        @DisplayName("createReader registers the reader in getReaders()")
        void createReader_registersReader() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            BufferReader<Integer> r = buf.createReader();
            assertTrue(buf.getReaders().contains(r));
        }

        @Test
        @DisplayName("multiple createReader calls all appear in getReaders()")
        void createReader_multiple_allRegistered() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            BufferReader<Integer> r1 = buf.createReader();
            BufferReader<Integer> r2 = buf.createReader();
            BufferReader<Integer> r3 = buf.createReader();
            List<BufferReader<Integer>> readers = buf.getReaders();
            assertEquals(3, readers.size());
            assertTrue(readers.contains(r1));
            assertTrue(readers.contains(r2));
            assertTrue(readers.contains(r3));
        }

        @Test
        @DisplayName("createReader before any writes — reader starts at position 0")
        void createReader_beforeWrites_startsAtZero() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            BufferReader<String> reader = buf.createReader();
            assertEquals(0L, reader.getReadPosition());
        }

        @Test
        @DisplayName("createReader after writes — reader starts at current writeCount")
        void createReader_afterWrites_startsAtWriteCount() {
            RingBuffer<String> buf = new RingBuffer<>(5);
            buf.writeItem("a");
            buf.writeItem("b");
            // writeCount is 2 at this point
            BufferReader<String> lateReader = buf.createReader();
            assertEquals(2L, lateReader.getReadPosition());
        }

        @Test
        @DisplayName("getReaders returns an unmodifiable view")
        void getReaders_isUnmodifiable() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            buf.createReader();
            List<BufferReader<Integer>> view = buf.getReaders();
            assertThrows(UnsupportedOperationException.class,
                    () -> view.add(buf.createReader()));
        }
    }

    // -----------------------------------------------------------------------
    // 4. Package-private helpers
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Package-private helpers")
    class PackagePrivateHelperTests {

        @Test
        @DisplayName("writeItem stores item and increments writeCount")
        void writeItem_storesAndIncrementsCount() {
            RingBuffer<String> buf = new RingBuffer<>(3);
            buf.writeItem("hello");
            assertEquals(1L, buf.getWriteCount());
        }

        @Test
        @DisplayName("readItem returns correct item by logical position")
        void readItem_returnsCorrectItem() {
            RingBuffer<String> buf = new RingBuffer<>(3);
            buf.writeItem("first");
            buf.writeItem("second");
            assertEquals("first",  buf.readItem(0));
            assertEquals("second", buf.readItem(1));
        }

        @Test
        @DisplayName("readItem wraps around correctly after overflow")
        void readItem_wrapsAroundCorrectly() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            buf.writeItem(10); // slot 0
            buf.writeItem(20); // slot 1
            buf.writeItem(30); // slot 2
            buf.writeItem(40); // slot 0 (overwrite)
            // Logical position 3 maps to slot 3 % 3 = 0, which now holds 40
            assertEquals(40, buf.readItem(3));
        }

        @Test
        @DisplayName("getOldestAvailablePosition is 0 when buffer not yet full")
        void oldestAvailable_zeroWhenNotFull() {
            RingBuffer<Integer> buf = new RingBuffer<>(5);
            buf.writeItem(1);
            buf.writeItem(2);
            assertEquals(0L, buf.getOldestAvailablePosition());
        }

        @Test
        @DisplayName("getOldestAvailablePosition advances after overflow")
        void oldestAvailable_advancesAfterOverflow() {
            RingBuffer<Integer> buf = new RingBuffer<>(3);
            // write 5 items into capacity-3 buffer
            for (int i = 1; i <= 5; i++) buf.writeItem(i);
            // writeCount = 5, oldest = max(0, 5-3) = 2
            assertEquals(2L, buf.getOldestAvailablePosition());
        }

        @Test
        @DisplayName("getOldestAvailablePosition is 0 for empty buffer")
        void oldestAvailable_zeroForEmptyBuffer() {
            assertEquals(0L, new RingBuffer<>(4).getOldestAvailablePosition());
        }
    }
}
