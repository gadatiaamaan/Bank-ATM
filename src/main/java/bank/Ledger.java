package bank;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** A file of events that is only ever added to. */
final class Ledger implements Closeable {
    private final FileChannel file;

    private Ledger(FileChannel file) {
        this.file = file;
    }

    static Ledger open(Path path) throws IOException {
        FileChannel file = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.READ,
                StandardOpenOption.WRITE);
        try {
            // Two programs adding to the same file would not see each other's withdrawals
            if (file.tryLock() != null) {
                return new Ledger(file);
            }
        } catch (OverlappingFileLockException e) {
            // Already open in this program
        }
        file.close();
        throw new IOException("the file is in use by another ATM");
    }

    /** Reads every event from the start. */
    List<Event> readAll() throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(Math.toIntExact(file.size()));
        file.position(0);
        while (buffer.hasRemaining() && file.read(buffer) >= 0) {
            // Keeps reading until the buffer is full
        }
        String text = new String(buffer.array(), StandardCharsets.UTF_8);

        // A last line without a line break was cut off while saving, so it was
        // never confirmed to anyone. Removing it makes room for the next event.
        int end = text.lastIndexOf('\n') + 1;
        long endInBytes = text.substring(0, end).getBytes(StandardCharsets.UTF_8).length;
        if (endInBytes < file.size()) {
            file.truncate(endInBytes);
        }
        file.position(endInBytes);

        List<Event> events = new ArrayList<>();
        for (String line : text.substring(0, end).lines().toList()) {
            try {
                events.add(Event.parse(line));
            } catch (RuntimeException e) {
                throw new IOException("line " + (events.size() + 1) + " is damaged", e);
            }
        }
        return events;
    }

    /** Returns once the event is on the disk, not just in memory. */
    void append(Event event) throws IOException {
        long start = file.position();
        ByteBuffer line = ByteBuffer.wrap((event.toLine() + "\n").getBytes(StandardCharsets.UTF_8));
        try {
            while (line.hasRemaining()) {
                file.write(line);
            }
            file.force(false);
        } catch (IOException e) {
            file.truncate(start);  // Takes back a line that was only partly written
            file.position(start);
            throw e;
        }
    }

    @Override
    public void close() throws IOException {
        file.close();
    }
}
