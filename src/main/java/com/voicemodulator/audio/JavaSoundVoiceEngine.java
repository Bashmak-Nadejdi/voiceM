package com.voicemodulator.audio;

import com.voicemodulator.audio.dsp.AudioEffect;
import com.voicemodulator.audio.dsp.EffectChain;
import com.voicemodulator.exception.AudioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.util.Optional;

/**
 * {@link VoiceEngine} on the Java Sound API: 16-bit mono PCM is read from the
 * input line in blocks on a dedicated high-priority thread, converted to float,
 * run through the current effect, scaled and written to the output line
 * (and optionally to a monitor line on the default device).
 * <p>
 * Note: Java cannot create a virtual microphone. To use the processed voice in
 * Discord/Zoom/games, select a virtual audio cable (e.g. VB-CABLE "CABLE Input")
 * as the output device and its counterpart as the microphone in the chat app.
 */
public class JavaSoundVoiceEngine implements VoiceEngine {

    private static final Logger log = LoggerFactory.getLogger(JavaSoundVoiceEngine.class);

    /** Device buffers hold this many processing blocks. */
    private static final int LINE_BUFFER_BLOCKS = 4;

    private final JavaSoundDevices devices;

    private volatile AudioEffect effect = EffectChain.empty();
    private volatile boolean bypass;
    private volatile float outputVolume = 1f;
    private volatile AudioLevelListener levelListener;
    private volatile boolean running;

    private VoiceEngineConfig config;
    private Thread worker;
    private TargetDataLine input;
    private SourceDataLine output;
    private SourceDataLine monitor;
    private AutoGain autoGain;

    public JavaSoundVoiceEngine(JavaSoundDevices devices) {
        this.devices = devices;
    }

    @Override
    public synchronized void start(VoiceEngineConfig cfg) {
        if (worker != null) {
            stop(); // also cleans up after a worker that died with an error (running == false, lines open)
        }
        AudioFormat format = new AudioFormat(cfg.sampleRate(), 16, 1, true, false);
        int blockBytes = cfg.bufferFrames() * format.getFrameSize();
        int lineBytes = blockBytes * LINE_BUFFER_BLOCKS;
        try {
            input = devices.openInput(cfg.inputDevice(), format, lineBytes);
            output = devices.openOutput(cfg.outputDevice(), format, lineBytes);
            // Monitoring only makes sense when the voice goes to a non-default device (e.g. a virtual cable).
            if (cfg.monitor() && cfg.outputDevice() != null) {
                monitor = devices.openOutput(null, format, lineBytes);
            }
        } catch (AudioException e) {
            closeLines();
            throw e;
        }
        this.config = cfg;
        this.bypass = cfg.bypass();
        this.outputVolume = (float) cfg.outputVolume();
        this.autoGain = new AutoGain(cfg.sampleRate());
        this.running = true;

        input.start();
        output.start();
        if (monitor != null) {
            monitor.start();
        }
        worker = new Thread(() -> processLoop(blockBytes), "voice-engine");
        worker.setDaemon(true);
        worker.setPriority(Thread.MAX_PRIORITY);
        worker.start();
        log.info("Voice engine started: in='{}', out='{}', monitor={}, {} Hz, block {} frames, effect {}",
                orDefault(cfg.inputDevice()), orDefault(cfg.outputDevice()), monitor != null,
                (int) cfg.sampleRate(), cfg.bufferFrames(), effect.name());
    }

    private void processLoop(int blockBytes) {
        byte[] bytes = new byte[blockBytes];
        float[] samples = new float[blockBytes / 2];
        try {
            while (running) {
                int n = input.read(bytes, 0, bytes.length);
                if (n <= 0) {
                    continue;
                }
                int count = PcmConverter.toFloats(bytes, n, samples);
                autoGain.process(samples, count); // quiet mics -> normal speech level
                float inPeak = PcmConverter.peak(samples, count);

                if (!bypass) {
                    effect.process(samples, 0, count);
                }
                float vol = outputVolume;
                if (vol != 1f) {
                    for (int i = 0; i < count; i++) {
                        samples[i] *= vol;
                    }
                }
                for (int i = 0; i < count; i++) {
                    samples[i] = AutoGain.softLimit(samples[i]);
                }
                float outPeak = PcmConverter.peak(samples, count);
                PcmConverter.toBytes(samples, count, bytes);

                output.write(bytes, 0, n);
                SourceDataLine mon = monitor;
                if (mon != null && mon.available() >= n) { // never let the monitor stall the main path
                    mon.write(bytes, 0, n);
                }
                AudioLevelListener l = levelListener;
                if (l != null) {
                    l.onLevels(Math.min(1f, inPeak), Math.min(1f, outPeak));
                }
            }
        } catch (RuntimeException e) {
            log.error("Voice engine stopped due to an error", e);
            running = false;
        }
    }

    @Override
    public synchronized void stop() {
        if (worker == null) {
            return;
        }
        running = false;
        if (input != null) {
            input.stop(); // unblocks a pending read()
        }
        try {
            worker.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        worker = null;
        closeLines();
        config = null;
        log.info("Voice engine stopped");
    }

    private void closeLines() {
        if (input != null) {
            input.close();
            input = null;
        }
        if (output != null) {
            output.close();
            output = null;
        }
        if (monitor != null) {
            monitor.close();
            monitor = null;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public synchronized Optional<VoiceEngineConfig> currentConfig() {
        return Optional.ofNullable(config);
    }

    @Override
    public void setEffect(AudioEffect effect) {
        this.effect = effect == null ? EffectChain.empty() : effect;
        log.debug("Voice effect -> {}", this.effect.name());
    }

    @Override
    public AudioEffect currentEffect() {
        return effect;
    }

    @Override
    public void setBypass(boolean bypass) {
        this.bypass = bypass;
    }

    @Override
    public void setOutputVolume(double volume) {
        this.outputVolume = (float) Math.min(1.0, Math.max(0.0, volume));
    }

    @Override
    public void setLevelListener(AudioLevelListener listener) {
        this.levelListener = listener;
    }

    private static String orDefault(String device) {
        return device == null ? "<default>" : device;
    }
}
