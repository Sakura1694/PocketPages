package dev.pages;

final class EditSession {
    enum Result {
        WAIT, SAVED, FINISHED, REJECTED, CHANGED, TIMEOUT
    }

    record Reply(int token, boolean accepted, int fingerprint) {}

    private static int sequence;
    private int pending;
    private boolean finish;
    private long deadline;

    boolean busy() {
        return this.pending != 0;
    }

    int start(boolean finish, long now) {
        if (busy()) throw new IllegalStateException("An edit is still pending");
        if (++sequence == 0) sequence++;
        this.pending = sequence;
        this.finish = finish;
        this.deadline = now + 10000L;
        return this.pending;
    }

    Result poll(Reply reply, int currentFingerprint, long now) {
        if (!busy()) return Result.WAIT;
        if (reply != null && reply.token() == this.pending) {
            this.pending = 0;
            if (!reply.accepted()) return Result.REJECTED;
            if (reply.fingerprint() != currentFingerprint) return Result.CHANGED;
            return this.finish ? Result.FINISHED : Result.SAVED;
        }
        if (now < this.deadline) return Result.WAIT;
        this.pending = 0;
        return Result.TIMEOUT;
    }
}
