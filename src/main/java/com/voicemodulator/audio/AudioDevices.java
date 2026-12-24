package com.voicemodulator.audio;

import java.util.List;

/** Enumerates the system's audio devices. */
public interface AudioDevices {

    /** Devices that can capture audio (microphones, line-in, virtual cable outputs). */
    List<AudioDeviceInfo> listInputDevices();

    /** Devices that can play audio (speakers, headphones, virtual cable inputs). */
    List<AudioDeviceInfo> listOutputDevices();
}
