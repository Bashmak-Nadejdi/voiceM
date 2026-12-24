package com.voicemodulator.model;

/**
 * Per-profile audio and behaviour settings (one row per profile).
 * Device names are the {@code Mixer.Info#getName()} values from Java Sound;
 * {@code null} means "use system default".
 */
public class AppSettings {

    public static final float DEFAULT_SAMPLE_RATE = 44_100f;
    public static final int DEFAULT_BUFFER_SIZE = 1024;

    private Long profileId;
    private String inputDeviceName;
    private String outputDeviceName;
    private double masterVolume = 1.0;
    private double soundboardVolume = 1.0;
    /** Whether the voice changer is processing the microphone signal. */
    private boolean voiceChangerEnabled = true;
    /** "Hear myself": route processed voice to the local output for monitoring. */
    private boolean monitorEnabled;
    private float sampleRate = DEFAULT_SAMPLE_RATE;
    /** Audio buffer size in frames; smaller = lower latency, higher CPU risk. */
    private int bufferSize = DEFAULT_BUFFER_SIZE;
    private String pushToTalkHotkey;

    public AppSettings() {
    }

    /** Settings with defaults for the given profile. */
    public static AppSettings defaultsFor(Long profileId) {
        AppSettings s = new AppSettings();
        s.profileId = profileId;
        return s;
    }

    public Long getProfileId() {
        return profileId;
    }

    public void setProfileId(Long profileId) {
        this.profileId = profileId;
    }

    public String getInputDeviceName() {
        return inputDeviceName;
    }

    public void setInputDeviceName(String inputDeviceName) {
        this.inputDeviceName = inputDeviceName;
    }

    public String getOutputDeviceName() {
        return outputDeviceName;
    }

    public void setOutputDeviceName(String outputDeviceName) {
        this.outputDeviceName = outputDeviceName;
    }

    public double getMasterVolume() {
        return masterVolume;
    }

    public void setMasterVolume(double masterVolume) {
        this.masterVolume = masterVolume;
    }

    public double getSoundboardVolume() {
        return soundboardVolume;
    }

    public void setSoundboardVolume(double soundboardVolume) {
        this.soundboardVolume = soundboardVolume;
    }

    public boolean isVoiceChangerEnabled() {
        return voiceChangerEnabled;
    }

    public void setVoiceChangerEnabled(boolean voiceChangerEnabled) {
        this.voiceChangerEnabled = voiceChangerEnabled;
    }

    public boolean isMonitorEnabled() {
        return monitorEnabled;
    }

    public void setMonitorEnabled(boolean monitorEnabled) {
        this.monitorEnabled = monitorEnabled;
    }

    public float getSampleRate() {
        return sampleRate;
    }

    public void setSampleRate(float sampleRate) {
        this.sampleRate = sampleRate;
    }

    public int getBufferSize() {
        return bufferSize;
    }

    public void setBufferSize(int bufferSize) {
        this.bufferSize = bufferSize;
    }

    public String getPushToTalkHotkey() {
        return pushToTalkHotkey;
    }

    public void setPushToTalkHotkey(String pushToTalkHotkey) {
        this.pushToTalkHotkey = pushToTalkHotkey;
    }

    @Override
    public String toString() {
        return "AppSettings{profileId=" + profileId + ", input='" + inputDeviceName
                + "', output='" + outputDeviceName + "', masterVolume=" + masterVolume
                + ", voiceChangerEnabled=" + voiceChangerEnabled + ", monitorEnabled=" + monitorEnabled
                + ", sampleRate=" + sampleRate + ", bufferSize=" + bufferSize + '}';
    }
}
