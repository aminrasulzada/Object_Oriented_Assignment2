package ringbuffer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link BufferWriter}.
 *
 * <p>{@code BufferWriter} instances are obtained exclusively via
 * {@link RingBuffer#createWriter()}, which matches production usage.  The
 * package-private constructor is not invoked directly so that the single-writer
 * invariant is exercised together with write semantics.</p>
 *
 * <h2>Testability notes</h2>
 * <ul>
 *   <li>{@code BufferWriter} has no public state of its own; all observable
 *       effects are visible through {@code RingBuffer} accessors or a
 *       {@code BufferReader}.  Tests therefore use those as assertion points.</li>
 *   <li>There is no {@code close()} or detach API on {@code BufferWriter}, so
 *       "release writer" scenarios cannot be tested.</li>
 * </ul>
 */
@DisplayName("BufferWriter")
class BufferWriterTest {

    private RingBuffer<String> buf;
    private BufferWriter<String> writer;

    @BeforeEach
    void setUp() {
        buf = new RingBuffer<>(5);
        writer = buf.createWriter();
    }

    // -----------------------------------------------------------------------
    // write() — argument validation
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("write() — null rejection")
    class NullRejectionTests {

        @Test
        @DisplayName("write(null) throws IllegalArgumentException")
        void writeNull_throwsIllegalArgumentException() {
            assertThrows(IllegalArgumentException.class,
                    () -> writer.write(null));
        }

        @Test
        @DisplayName("write(null) does not advance writeCount")
        void writeNull_doesNotAdvanceWriteCount() {
            try { writer.write(null); } catch (IllegalArgumentException ignored) {}
            assertEquals(0L, buf.getWriteCount());
        }

        @Test
        @DisplayName("write(null) exception message is non-empty")
        void writeNull_exceptionMessage_nonEmpty() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> writer.write(null));
            assertNotNull(ex.getMessage());
            assertFalse(ex.getMessage().isBlank());
        }
    }

    // -----------------------------------------------------------------------
    // write() — normal writes
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("write() — normal writes")
    class NormalWriteTests {

        @Test
        @DisplayName("one write increments writeCount to 1")
        void singleWrite_incrementsWriteCount() {
            writer.write("hello");
            assertEquals(1L, buf.getWriteCount());
        }

        @Test
        @DisplayName("N writes increment writeCount to N")
        void multipleWrites_writeCountMatchesN() {
            int n = 4;
            for (int i = 0; i < n; i++) writer.write("item" + i);
            assertEquals((long) n, buf.getWriteCount());
        }

        @Test
        @DisplayName("written items are readable via a BufferReader in order")
        void writtenItems_areReadableInOrder() {
            RingBuffer<Integer> ibuf = new RingBuffer<>(5);
            BufferReader<Integer> reader = ibuf.createReader();
            BufferWriter<Integer> iwriter = ibuf.createWriter();

            iwriter.write(1);
            iwriter.write(2);
            iwriter.write(3);

            assertEquals(1, reader.read());
            assertEquals(2, reader.read());
            assertEquals(3, reader.read());
        }

        @Test
        @DisplayName("write makes isFull true once capacity is reached")
        void write_makesIsFullTrue_atCapacity() {
            RingBuffer<String> small = new RingBuffer<>(3);
            BufferWriter<String> w = small.createWriter();
            assertFalse(small.isFull());
            w.write("a");
            w.write("b");
            w.write("c");
            assertTrue(small.isFull());
        }

        @Test
        @DisplayName("empty-string write is accepted (only null is rejected)")
        void emptyString_isAccepted() {
            assertDoesNotThrow(() -> writer.write(""));
            assertEquals(1L, buf.getWriteCount());
        }

        @Test
        @DisplayName("write returns void (no return value contract to break)")
        void write_returnsVoid_noException() {
            // Just confirms write() does not throw for a valid item
            assertDoesNotThrow(() -> writer.write("valid"));
        }
    }

    // -----------------------------------------------------------------------
    // write() — overflow / overwrite behaviour
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("write() — overflow and overwrite")
    class OverwriteTests {

        @Test
        @DisplayName("write past capacity overwrites oldest slot (circular)")
        void writePastCapacity_overwritesOldestSlot() {
            RingBuffer<Integer> ibuf = new RingBuffer<>(3);
            BufferWriter<Integer> iw = ibuf.createWriter();
            BufferReader<Integer> reader = ibuf.createReader();

            iw.write(1);
            iw.write(2);
            iw.write(3);
            iw.write(4); // overwrites slot 0 (was 1)

            // The reader fast-forwards; it should now read 2, 3, 4
            assertEquals(2, reader.read());
            assertEquals(3, reader.read());
            assertEquals(4, reader.read());
            assertFalse(reader.hasNext());
        }

        @Test
        @DisplayName("size stays at capacity after many overwrites")
        void manyOverwrites_sizeStaysAtCapacity() {
            RingBuffer<Integer> ibuf = new RingBuffer<>(3);
            BufferWriter<Integer> iw = ibuf.createWriter();
            for (int i = 0; i < 20; i++) iw.write(i);
            assertEquals(3, ibuf.size());
        }

        @Test
        @DisplayName("writeCount continues growing past capacity")
        void writeCount_growsPastCapacity() {
            RingBuffer<String> s = new RingBuffer<>(2);
            BufferWriter<String> sw = s.createWriter();
            sw.write("a");
            sw.write("b");
            sw.write("c");
            assertEquals(3L, s.getWriteCount());
        }

        @Test
        @DisplayName("capacity-1 buffer: each write overwrites the previous")
        void capacityOne_eachWriteOverwritesPrevious() {
            RingBuffer<String> one = new RingBuffer<>(1);
            BufferWriter<String> ow = one.createWriter();
            BufferReader<String> or = one.createReader();

            ow.write("first");
            assertEquals("first", or.read());

            ow.write("second");
            assertEquals("second", or.read()); // reads directly after write
        }
    }
}
