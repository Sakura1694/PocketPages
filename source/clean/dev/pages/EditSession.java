package dev.pages;

final class EditSession {
  private static int sequence;
  private int pending;
  private boolean finish;
  private long deadline;

  boolean busy() {
    return this.pending != 0;
  }

  int start(boolean finish, long now) {
    if (this.busy()) {
      throw new IllegalStateException("An edit is still pending");
    } else {
      if (++sequence == 0) {
        sequence++;
      }

      this.pending = sequence;
      this.finish = finish;
      this.deadline = now + 10000L;
      return this.pending;
    }
  }

  EditSession.Result poll(EditSession.Reply reply, int currentFingerprint, long now) {
    if (!this.busy()) {
      return EditSession.Result.WAIT;
    } else if (reply != null && reply.token == this.pending) {
      this.pending = 0;
      if (!reply.accepted) {
        return EditSession.Result.REJECTED;
      } else if (reply.fingerprint != currentFingerprint) {
        return EditSession.Result.CHANGED;
      } else {
        return this.finish ? EditSession.Result.FINISHED : EditSession.Result.SAVED;
      }
    } else if (now < this.deadline) {
      return EditSession.Result.WAIT;
    } else {
      this.pending = 0;
      return EditSession.Result.TIMEOUT;
    }
  }

  record Reply(int token, boolean accepted, int fingerprint, String reason) {
    Reply(int token, boolean accepted, int fingerprint) {
      this(token, accepted, fingerprint, "");
    }
  }

  static enum Result {
    WAIT,
    SAVED,
    FINISHED,
    REJECTED,
    CHANGED,
    TIMEOUT;
  }
}
