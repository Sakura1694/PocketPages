package dev.pages;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player server-side token-bucket rate limiter for PocketPages C2S packets.
 * Absorbs legitimate fast-click / drag-swipe / high-latency bursts (160 burst, 60/sec refill)
 * while preventing abusive flood storms on public dedicated servers.
 */
final class PacketLimiter {
  static final double CAPACITY = 160.0;
  static final double REFILL_PER_SEC = 60.0;

  private static final class Bucket {
    double tokens = CAPACITY;
    long lastNanos;

    Bucket(long nowNanos) {
      this.lastNanos = nowNanos;
    }

    synchronized boolean acquire(long nowNanos) {
      if (nowNanos > lastNanos) {
        double elapsed = Math.min(10.0, (nowNanos - lastNanos) / 1_000_000_000.0);
        tokens = Math.min(CAPACITY, tokens + elapsed * REFILL_PER_SEC);
        lastNanos = nowNanos;
      }
      if (tokens < 1.0) return false;
      tokens -= 1.0;
      return true;
    }
  }

  private static final Map<UUID, Bucket> BUCKETS = new ConcurrentHashMap<>();

  private PacketLimiter() {}

  static boolean allow(UUID playerId) {
    return allow(playerId, System.nanoTime());
  }

  static boolean allow(UUID playerId, long nowNanos) {
    if (playerId == null) return false;
    return BUCKETS.computeIfAbsent(playerId, id -> new Bucket(nowNanos)).acquire(nowNanos);
  }

  static void clear(UUID playerId) {
    if (playerId != null) BUCKETS.remove(playerId);
  }

  static void clearAll() {
    BUCKETS.clear();
  }
}
