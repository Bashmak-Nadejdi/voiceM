package com.voicemodulator.testutil;

import com.voicemodulator.audio.AudioLevelListener;
import com.voicemodulator.audio.VoiceEngine;
import com.voicemodulator.audio.VoiceEngineConfig;
import com.voicemodulator.audio.dsp.AudioEffect;
import com.voicemodulator.audio.dsp.EffectChain;

import java.util.Optional;

/** In-memory {@link VoiceEngine} that records what the service layer asked it to do. */
public class FakeVoiceEngine implements VoiceEngine {

    public int starts;
    public int stops;
    public boolean running;
    public VoiceEngineConfig config;
    public AudioEffect effect = EffectChain.empty();
    public boolean bypass;
    public double outputVolume = 1.0;

    @Override
    public void start(VoiceEngineConfig cfg) {
        starts++;
        running = true;
        config = cfg;
        bypass = cfg.bypass();
        outputVolume = cfg.outputVolume();
    }

    @Override
    public void stop() {
        if (running) {
            stops++;
        }
        running = false;
        config = null;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public Optional<VoiceEngineConfig> currentConfig() {
        return Optional.ofNullable(config);
    }

    @Override
    public void setEffect(AudioEffect effect) {
        this.effect = effect;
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
        this.outputVolume = volume;
    }

    @Override
    public void setLevelListener(AudioLevelListener listener) {
        // not needed in tests
    }
}
