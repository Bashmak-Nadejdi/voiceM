package com.voicemodulator.audio;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Control over one sound that is playing (or has finished). */
public final class PlaybackHandle {

    private final String label;
    private final Runnable stopAction;
    private final CompletableFuture<Void> completion = new CompletableFuture<>();
    private volatile boolean stopRequested;

    /**
     * @param label      for logs/UI (e.g. the sound's name)
     * @param stopAction invoked once by {@link #stop()} to interrupt playback
     */
    public PlaybackHandle(String label, Runnable stopAction) {
        this.label = label;
        this.stopAction = stopAction;
    }

    public void stop() {
        if (!stopRequested) {
            stopRequested = true;
            stopAction.run();
        }
    }

    public boolean isStopRequested() {
        return stopRequested;
    }

    public boolean isPlaying() {
        return !completion.isDone();
    }

    /** Completes normally when playback ends or is stopped; exceptionally on a playback error. */
    public CompletableFuture<Void> completion() {
        return completion;
    }

    /** Waits for the end of playback. @return false on timeout */
    public boolean await(Duration timeout) {
        try {
            completion.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return true;
        } catch (TimeoutException e) {
            return false;
        } catch (ExecutionException e) {
            return true; // finished, with an error
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public String label() {
        return label;
    }

    /** For {@link SoundPlayer} implementations. */
    public void markCompleted() {
        completion.complete(null);
    }

    /** For {@link SoundPlayer} implementations. */
    public void markFailed(Throwable error) {
        completion.completeExceptionally(error);
    }

    /** Combines several handles (e.g. main output + monitor) into one. */
    public static PlaybackHandle combine(String label, PlaybackHandle... handles) {
        PlaybackHandle combined = new PlaybackHandle(label, () -> {
            for (PlaybackHandle h : handles) {
                h.stop();
            }
        });
        CompletableFuture<?>[] futures = new CompletableFuture<?>[handles.length];
        for (int i = 0; i < handles.length; i++) {
            futures[i] = handles[i].completion();
        }
        CompletableFuture.allOf(futures).whenComplete((v, err) -> {
            if (err == null) {
                combined.markCompleted();
            } else {
                combined.markFailed(err);
            }
        });
        return combined;
    }

    /** A handle for playback that finished immediately — useful for fakes and no-op players. */
    public static PlaybackHandle completed(String label) {
        PlaybackHandle h = new PlaybackHandle(label, () -> { });
        h.markCompleted();
        return h;
    }

    @Override
    public String toString() {
        return "PlaybackHandle{" + label + (isPlaying() ? ", playing" : ", done") + '}';
    }
}
