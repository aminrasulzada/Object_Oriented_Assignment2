package ringbuffer;

/**
 * Reader view of a {@link RingBuffer}.
 *
 * <p>Each reader keeps its own position, so multiple readers can read the same
 * buffer independently. Reading does not remove data from the buffer.</p>
 *
 * <p>If the writer overwrites items that this reader has not consumed yet, this
 * reader will skip forward to the oldest still-available position and count the
 * number of missed items.</p>
 *
 * @param <T> element type
 */
public class BufferReader<T> {

    private final RingBuffer<T> buffer;
    private long readPosition;
    private long missedItems;

    /**
     * Package-private: create readers via {@link RingBuffer#createReader()}.
     */
    BufferReader(RingBuffer<T> buffer, long startPosition) {
        this.buffer = buffer;
        this.readPosition = startPosition;
        this.missedItems = 0;
    }

    /**
     * @return true if there is at least one unread item for this reader
     */
    public boolean hasNext() {
        return readPosition < buffer.getWriteCount();
    }

    /**
     * Reads the next item for this reader.
     *
     * @return next item, or null if nothing is available right now
     */
    public T read() {
        if (!hasNext()) {
            return null;
        }

        // If we fell behind and data got overwritten, jump to the oldest valid item.
        long oldestAvailable = buffer.getOldestAvailablePosition();
        if (readPosition < oldestAvailable) {
            long missed = oldestAvailable - readPosition;
            missedItems += missed;
            readPosition = oldestAvailable;
        }

        T item = buffer.readItem(readPosition);
        readPosition++;
        return item;
    }

    /**
     * @return the logical position this reader will read next
     */
    public long getReadPosition() {
        return readPosition;
    }

    /**
     * @return total items missed due to overwrites
     */
    public long getMissedItems() {
        return missedItems;
    }
}
