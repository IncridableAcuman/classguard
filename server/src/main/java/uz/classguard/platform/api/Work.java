package uz.classguard.platform.api;

/**
 * Work done inside one storage transaction. The session is valid only while {@link #run} runs, and only
 * on the calling thread. Any exception rolls the transaction back.
 */
@FunctionalInterface
public interface Work<T> {

    T run(StorageSession session);
}
