package ringbuffer;

/**
 * Writer handle for a {@link RingBuffer}.
 *
 * <p>Only one writer is allowed per buffer (created via {@link RingBuffer#createWriter()}).
 * When the buffer is full, new writes overwrite the oldest slot.</p>
 *
 * @param <T> element type
 */
public class BufferWriter<T> {

    private final RingBuffer<T> buffer;

    /** Package-private: create via {@link RingBuffer#createWriter()}. */
    BufferWriter(RingBuffer<T> buffer) {
        this.buffer = buffer;
    }

    /**
     * Writes one item to the buffer.
     *
     * @param item item to write (not null)
     */
    public void write(T item) {
        if (item == null) {
            throw new IllegalArgumentException("Cannot write null into the buffer.");
        }
        buffer.writeItem(item);
    }
}
