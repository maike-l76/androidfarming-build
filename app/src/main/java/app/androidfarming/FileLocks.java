package app.androidfarming;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;

/**
 * Cross-process file locks that never wait forever. A floating-window process may hold a lock for a
 * moment; waiting a short, bounded time keeps the screen responsive instead of freezing the phone.
 */
final class FileLocks {
    static final long WAIT_MS = 1500L;

    private FileLocks() {
    }

    /** Returns the lock, or null when it stayed busy for WAIT_MS. */
    static FileLock tryAcquire(FileChannel channel) throws IOException, InterruptedException {
        long until = System.currentTimeMillis() + WAIT_MS;
        while (true) {
            try {
                FileLock lock = channel.tryLock();
                if (lock != null) {
                    return lock;
                }
            } catch (OverlappingFileLockException busy) {
                // Held by another lock in this same process: wait and try again.
            }
            if (System.currentTimeMillis() > until) {
                return null;
            }
            Thread.sleep(15L);
        }
    }
}
