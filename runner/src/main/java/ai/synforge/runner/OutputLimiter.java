package ai.synforge.runner;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Caps command output while always reading it to the end, so a noisy command can neither fill the runner's
 * memory nor block on a full pipe. It keeps the start and the end, because build errors are usually last.
 */
final class OutputLimiter {

    /** @param totalBytes size of the whole output, including what was left out */
    record Output(String text, boolean truncated, long totalBytes) {
    }

    private final byte[] head;
    private final byte[] tail;
    private long total;

    /** @param maxBytes how much output to keep; the marker for the gap is added on top */
    OutputLimiter(int maxBytes) {
        if (maxBytes < 2) {
            throw new IllegalArgumentException("maxBytes must be at least 2");
        }
        head = new byte[maxBytes / 2];
        tail = new byte[maxBytes - head.length];
    }

    void readAll(InputStream in) throws IOException {
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) != -1; ) {
            append(buffer, n);
        }
    }

    private synchronized void append(byte[] data, int length) {
        for (int i = 0; i < length; i++, total++) {
            if (total < head.length) {
                head[(int) total] = data[i];
            } else {
                tail[(int) ((total - head.length) % tail.length)] = data[i];
            }
        }
    }

    /** What has been read so far. Safe to call while another thread is still reading. */
    synchronized Output output() {
        int headLength = (int) Math.min(total, head.length);
        long afterHead = total - headLength;
        int tailLength = (int) Math.min(afterHead, tail.length);
        byte[] kept = new byte[headLength + tailLength];
        System.arraycopy(head, 0, kept, 0, headLength);
        for (int i = 0; i < tailLength; i++) {
            kept[headLength + i] = tail[(int) ((afterHead - tailLength + i) % tail.length)];
        }
        if (afterHead <= tail.length) {
            return new Output(new String(kept, StandardCharsets.UTF_8), false, total);
        }

        // Do not cut a UTF-8 character in half at either side of the gap.
        int headEnd = completeEnd(kept, headLength);
        int tailStart = headLength;
        while (tailStart < kept.length && tailStart < headLength + 3 && isContinuation(kept[tailStart])) {
            tailStart++;
        }
        long omitted = total - headEnd - (kept.length - tailStart);
        String text = new String(kept, 0, headEnd, StandardCharsets.UTF_8)
                + "\n[... " + omitted + " bytes left out ...]\n"
                + new String(kept, tailStart, kept.length - tailStart, StandardCharsets.UTF_8);
        return new Output(text, true, total);
    }

    /** The end of the last complete character in the first {@code length} bytes. */
    private static int completeEnd(byte[] bytes, int length) {
        int start = length - 1;
        while (start > 0 && start > length - 4 && isContinuation(bytes[start])) {
            start--;
        }
        int first = bytes[start] & 0xFF;
        int size = first >= 0xF0 ? 4 : first >= 0xE0 ? 3 : first >= 0xC0 ? 2 : 1;
        return start + size > length ? start : length;
    }

    private static boolean isContinuation(byte b) {
        return (b & 0xC0) == 0x80;
    }
}
