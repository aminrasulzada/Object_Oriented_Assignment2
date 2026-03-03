package ringbuffer;

/**
 * Small console demo for the ring buffer.
 *
 * <p>Shows multiple readers moving independently, and what happens when a reader
 * falls behind and the writer overwrites old items.</p>
 */
public class Main {

    public static void main(String[] args) {

        System.out.println("=== Ring Buffer Demo (Single Writer, Multiple Readers) ===\n");

        // Quick warm-up: write a few items into a capacity-5 buffer.
        RingBuffer<String> ringBuffer = new RingBuffer<>(5);
        System.out.println("RingBuffer created with capacity: " + ringBuffer.getCapacity());

        // Single-writer rule is enforced by RingBuffer.
        BufferWriter<String> writer = ringBuffer.createWriter();
        System.out.println("Writer created.\n");

        // Write a few items.
        System.out.println("--- Writing 3 items ---");
        writer.write("A");
        writer.write("B");
        writer.write("C");
        System.out.println("Wrote: A, B, C");
        System.out.println("Buffer size: " + ringBuffer.size() + "\n");

        // Note: createReader() starts at the current write position.

        System.out.println("=== Scenario 1: Two Readers, Both Keep Up ===\n");

        RingBuffer<Integer> buf1 = new RingBuffer<>(5);
        BufferWriter<Integer> w1 = buf1.createWriter();

        // Readers created before writing start at position 0.
        BufferReader<Integer> readerA = buf1.createReader();
        BufferReader<Integer> readerB = buf1.createReader();
        System.out.println("Created ReaderA and ReaderB (starting at position 0).");

        // Writer adds items; both readers can read them.
        w1.write(10);
        w1.write(20);
        w1.write(30);
        System.out.println("Writer wrote: 10, 20, 30");

        // ReaderA reads everything available.
        System.out.println("\nReaderA reads:");
        while (readerA.hasNext()) {
            System.out.println("  -> " + readerA.read());
        }

        // ReaderB can read the same items (independent position).
        System.out.println("ReaderB reads:");
        while (readerB.hasNext()) {
            System.out.println("  -> " + readerB.read());
        }

        System.out.println("\nBoth readers consumed all items independently.");
        System.out.println("ReaderA position: " + readerA.getReadPosition());
        System.out.println("ReaderB position: " + readerB.getReadPosition());

        System.out.println("\n=== Second case: Slow Reader Misses Data ===\n");

        RingBuffer<Integer> buf2 = new RingBuffer<>(4);
        BufferWriter<Integer> w2 = buf2.createWriter();

        BufferReader<Integer> fastReader = buf2.createReader();
        BufferReader<Integer> slowReader = buf2.createReader();
        System.out.println("Created FastReader and SlowReader (capacity = 4).");

        // Fill the buffer.
        w2.write(1);
        w2.write(2);
        w2.write(3);
        w2.write(4);
        System.out.println("Writer wrote: 1, 2, 3, 4  (buffer now full)");

        // Fast reader keeps up.
        System.out.println("\nFastReader reads all 4 items:");
        while (fastReader.hasNext()) {
            System.out.println("  -> " + fastReader.read());
        }

        // Slow reader waits.
        System.out.println("\nSlowReader has NOT read yet.");

        // These writes overwrite old slots (capacity = 4).
        w2.write(5);
        w2.write(6);
        w2.write(7);
        System.out.println("\nWriter wrote: 5, 6, 7  (overwrote oldest items)");

        // FastReader reads the 3 new items
        System.out.println("\nFastReader reads new items:");
        while (fastReader.hasNext()) {
            System.out.println("  -> " + fastReader.read());
        }
        System.out.println("FastReader missed items: " + fastReader.getMissedItems());

        // SlowReader now tries to read — it will have missed items
        System.out.println("\nSlowReader tries to catch up:");
        while (slowReader.hasNext()) {
            System.out.println("  -> " + slowReader.read());
        }
        System.out.println("SlowReader missed items: " + slowReader.getMissedItems());

        // ---- Case 3: reader that joins later ----
        System.out.println("\n=== Case 3: Late-Joining Reader ===\n");

        RingBuffer<String> buf3 = new RingBuffer<>(5);
        BufferWriter<String> w3 = buf3.createWriter();

        w3.write("X");
        w3.write("Y");
        System.out.println("Writer wrote: X, Y");

        // Late reader starts at the current write count (doesn't see X/Y).
        BufferReader<String> lateReader = buf3.createReader();
        System.out.println("LateReader created (will only see future writes).");

        w3.write("Z");
        System.out.println("Writer wrote: Z");

        System.out.println("\nLateReader reads:");
        while (lateReader.hasNext()) {
            System.out.println("  -> " + lateReader.read());
        }
        System.out.println("LateReader missed items: " + lateReader.getMissedItems());

        // ---- Case 4: trying to create a second writer throws ----
        System.out.println("\n=== Case 4: Single Writer Enforcement ===\n");
        try {
            buf3.createWriter();
            System.out.println("ERROR: Should not reach here.");
        } catch (IllegalStateException e) {
            System.out.println("Correctly prevented second writer: " + e.getMessage());
        }

        System.out.println("\n=== Complete ===");
    }
}

