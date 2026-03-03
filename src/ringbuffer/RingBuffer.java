package ringbuffer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Fixed-size ring buffer (circular array) with overwrite-on-full behavior.
 *
 * <p>Designed for a single writer and multiple independent readers. The buffer
 * tracks a logical write counter, and readers track their own logical positions.
 * Indexing into the array is done with {@code position % capacity}.</p>
 *
 * @param <T> element type
 */
public class RingBuffer<T> {

    private final Object[] buffer;
    private final int capacity;
    private long writeCount;
    private boolean writerCreated;
    private final List<BufferReader<T>> readers;

    /**
     * @param capacity buffer capacity (must be > 0)
     */
    public RingBuffer(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be a positive integer.");
        }
        this.capacity = capacity;
        this.buffer = new Object[capacity];
        this.writeCount = 0;
        this.writerCreated = false;
        this.readers = new ArrayList<>();
    }

    /** @return the fixed capacity */
    public int getCapacity() {
        return capacity;
    }

    /** @return total number of writes since creation */
    public long getWriteCount() {
        return writeCount;
    }

    /**
     * @return number of items currently retained (max = capacity)
     */
    public int size() {
        return (int) Math.min(writeCount, capacity);
    }

    /** @return true once the buffer has reached capacity at least once */
    public boolean isFull() {
        return writeCount >= capacity;
    }

    /** @return registered readers (read-only view) */
    public List<BufferReader<T>> getReaders() {
        return Collections.unmodifiableList(readers);
    }

    // Package-private helpers used by BufferWriter / BufferReader

    /** Writes at the current logical write position (overwrites when full). */
    void writeItem(T item) {
        int index = (int) (writeCount % capacity);
        buffer[index] = item;
        writeCount++;
    }

    /** Reads the item at a logical position (caller is responsible for validity). */
    @SuppressWarnings("unchecked")
    T readItem(long position) {
        int index = (int) (position % capacity);
        return (T) buffer[index];
    }

    /** @return oldest logical position still available (not overwritten) */
    long getOldestAvailablePosition() {
        return Math.max(0, writeCount - capacity);
    }

    // Factories enforce single-writer / multi-reader usage

    /**
     * Creates the single writer for this buffer.
     *
     * @throws IllegalStateException if called more than once
     */
    public BufferWriter<T> createWriter() {
        if (writerCreated) {
            throw new IllegalStateException("Only one writer is allowed per RingBuffer.");
        }
        writerCreated = true;
        return new BufferWriter<>(this);
    }

    /**
     * Creates a reader that starts at the current write position (reads only future writes).
     */
    public BufferReader<T> createReader() {
        BufferReader<T> reader = new BufferReader<>(this, writeCount);
        readers.add(reader);
        return reader;
    }
}
