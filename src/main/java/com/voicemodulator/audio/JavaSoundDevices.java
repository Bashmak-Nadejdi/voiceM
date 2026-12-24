package com.voicemodulator.audio;

import com.voicemodulator.audio.AudioDeviceInfo.Direction;
import com.voicemodulator.exception.AudioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Java Sound implementation of device enumeration plus helpers to open lines
 * on a device chosen by name. A {@code null} device name means the system default.
 * If a named device is missing (e.g. unplugged), the default is used and a warning logged,
 * so a stale setting never prevents the app from producing sound.
 */
public class JavaSoundDevices implements AudioDevices {

    private static final Logger log = LoggerFactory.getLogger(JavaSoundDevices.class);

    @Override
    public List<AudioDeviceInfo> listInputDevices() {
        return list(TargetDataLine.class, Direction.INPUT);
    }

    @Override
    public List<AudioDeviceInfo> listOutputDevices() {
        return list(SourceDataLine.class, Direction.OUTPUT);
    }

    private static List<AudioDeviceInfo> list(Class<? extends Line> lineClass, Direction direction) {
        Line.Info wanted = new Line.Info(lineClass);
        List<AudioDeviceInfo> result = new ArrayList<>();
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            try {
                if (AudioSystem.getMixer(mi).isLineSupported(wanted)) {
                    result.add(new AudioDeviceInfo(mi.getName(), mi.getDescription(), mi.getVendor(), direction));
                }
            } catch (RuntimeException e) {
                log.debug("Skipping mixer {}: {}", mi.getName(), e.toString());
            }
        }
        return result;
    }

    /** Finds a device by exact name that supports the given direction. */
    public Optional<Mixer.Info> findMixer(String name, Direction direction) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        Line.Info wanted = new Line.Info(direction == Direction.INPUT ? TargetDataLine.class : SourceDataLine.class);
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            if (mi.getName().equals(name)) {
                try {
                    if (AudioSystem.getMixer(mi).isLineSupported(wanted)) {
                        return Optional.of(mi);
                    }
                } catch (RuntimeException ignored) {
                    // fall through
                }
            }
        }
        return Optional.empty();
    }

    /** Opens (but does not start) a capture line. */
    public TargetDataLine openInput(String deviceName, AudioFormat format, int bufferBytes) {
        Mixer.Info mixer = resolve(deviceName, Direction.INPUT);
        try {
            // Note: getTargetDataLine(format, null) would search only the default *mixer*, which on
            // Windows may be a playback mixer without capture lines; the 1-arg form searches all.
            TargetDataLine line = mixer == null
                    ? AudioSystem.getTargetDataLine(format)
                    : AudioSystem.getTargetDataLine(format, mixer);
            line.open(format, bufferBytes);
            return line;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            throw new AudioException("Cannot open input device '" + displayName(deviceName) + "' with " + format, e);
        }
    }

    /** Opens (but does not start) a playback line. */
    public SourceDataLine openOutput(String deviceName, AudioFormat format, int bufferBytes) {
        Mixer.Info mixer = resolve(deviceName, Direction.OUTPUT);
        try {
            SourceDataLine line = mixer == null
                    ? AudioSystem.getSourceDataLine(format)
                    : AudioSystem.getSourceDataLine(format, mixer);
            line.open(format, bufferBytes);
            return line;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            throw new AudioException("Cannot open output device '" + displayName(deviceName) + "' with " + format, e);
        }
    }

    /** True if the default device supports the line type at all (false on headless machines). */
    public boolean isDefaultAvailable(Direction direction, AudioFormat format) {
        Class<? extends Line> cls = direction == Direction.INPUT ? TargetDataLine.class : SourceDataLine.class;
        return AudioSystem.isLineSupported(new DataLine.Info(cls, format));
    }

    private Mixer.Info resolve(String deviceName, Direction direction) {
        if (deviceName == null || deviceName.isBlank()) {
            return null; // system default
        }
        Optional<Mixer.Info> found = findMixer(deviceName, direction);
        if (found.isEmpty()) {
            log.warn("{} device '{}' not found, falling back to system default", direction, deviceName);
        }
        return found.orElse(null);
    }

    private static String displayName(String deviceName) {
        return deviceName == null || deviceName.isBlank() ? "<system default>" : deviceName;
    }
}
