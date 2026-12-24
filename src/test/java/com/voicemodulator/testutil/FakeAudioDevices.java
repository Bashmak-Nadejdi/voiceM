package com.voicemodulator.testutil;

import com.voicemodulator.audio.AudioDeviceInfo;
import com.voicemodulator.audio.AudioDeviceInfo.Direction;
import com.voicemodulator.audio.AudioDevices;

import java.util.List;

/** Fixed device list. */
public class FakeAudioDevices implements AudioDevices {

    @Override
    public List<AudioDeviceInfo> listInputDevices() {
        return List.of(new AudioDeviceInfo("Fake Mic", "test input", "test", Direction.INPUT));
    }

    @Override
    public List<AudioDeviceInfo> listOutputDevices() {
        return List.of(
                new AudioDeviceInfo("Fake Speakers", "test output", "test", Direction.OUTPUT),
                new AudioDeviceInfo("CABLE Input", "virtual cable", "test", Direction.OUTPUT));
    }
}
