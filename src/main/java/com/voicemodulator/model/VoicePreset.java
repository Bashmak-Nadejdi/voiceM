package com.voicemodulator.model;

import java.time.Instant;

/**
 * A voice effect preset: a named set of DSP parameters applied to the
 * microphone signal.
 * <p>
 * Built-in presets ship with the application ({@code builtIn = true},
 * {@code ownerProfileId = null}) and are read-only. Custom presets belong
 * to a single profile and may be edited or deleted by that profile.
 * <p>
 * Parameter ranges (enforced by the service layer):
 * <ul>
 *   <li>{@code pitchSemitones}: -24 .. +24</li>
 *   <li>{@code gainDb}: -30 .. +30</li>
 *   <li>{@code delayMs}: 0 .. 2000</li>
 *   <li>{@code delayFeedback}: 0.0 .. 0.95</li>
 *   <li>{@code delayMix}, {@code reverbMix}, {@code distortion}: 0.0 .. 1.0</li>
 * </ul>
 */
public class VoicePreset {

    public static final double MIN_PITCH = -24.0;
    public static final double MAX_PITCH = 24.0;
    public static final double MIN_GAIN_DB = -30.0;
    public static final double MAX_GAIN_DB = 30.0;
    public static final int MAX_DELAY_MS = 2000;
    public static final double MAX_DELAY_FEEDBACK = 0.95;
    public static final double MAX_LOW_CUT_HZ = 5_000;
    public static final double MAX_HIGH_CUT_HZ = 20_000;
    public static final double MAX_RING_MOD_HZ = 2_000;
    public static final double MAX_TREMOLO_HZ = 20;
    public static final double MAX_VIBRATO_HZ = 15;
    public static final double MIN_FORMANT = -12.0;
    public static final double MAX_FORMANT = 12.0;
    public static final double MAX_PITCH_JUMP = 12.0;
    public static final double MIN_HARMONY = -24.0;
    public static final double MAX_HARMONY = 24.0;
    public static final double MAX_FLANGER_HZ = 5.0;

    private Long id;
    private String name;
    private String description;
    private VoiceCategory category = VoiceCategory.CUSTOM;

    private double pitchSemitones;
    private double gainDb;
    private int delayMs;
    private double delayFeedback;
    private double delayMix;
    private double reverbMix;
    private double distortion;

    // tone and modulation effects (0 = off)
    private double lowCutHz;
    private double highCutHz;
    private double ringModHz;
    private double ringModMix;
    private double tremoloHz;
    private double tremoloDepth;
    private double vibratoHz;
    private double vibratoDepth;
    private double chorusMix;
    private double bitcrush;

    // voice character (formant = timbre in semitones, independent of pitch)
    private double formantSemitones;
    private double whisper;
    private double robot;
    private double pitchJump;
    private double stutter;

    // extra voices and a failing line (0 = off)
    private double harmony1Semitones;
    private double harmony2Semitones;
    private double harmonyMix;
    private double flangerHz;
    private double flangerMix;
    private double dropout;
    private double hiss;

    private boolean builtIn;
    private Long ownerProfileId;
    private Instant createdAt;
    private Instant updatedAt;

    public VoicePreset() {
    }

    public VoicePreset(String name, VoiceCategory category) {
        this.name = name;
        this.category = category;
    }

    /** Creates an editable copy (no id, not built-in) — used for "duplicate preset". */
    public VoicePreset copyAsCustom(String newName, Long ownerProfileId) {
        VoicePreset copy = new VoicePreset(newName, VoiceCategory.CUSTOM);
        copy.description = this.description;
        copy.pitchSemitones = this.pitchSemitones;
        copy.gainDb = this.gainDb;
        copy.delayMs = this.delayMs;
        copy.delayFeedback = this.delayFeedback;
        copy.delayMix = this.delayMix;
        copy.reverbMix = this.reverbMix;
        copy.distortion = this.distortion;
        copy.lowCutHz = this.lowCutHz;
        copy.highCutHz = this.highCutHz;
        copy.ringModHz = this.ringModHz;
        copy.ringModMix = this.ringModMix;
        copy.tremoloHz = this.tremoloHz;
        copy.tremoloDepth = this.tremoloDepth;
        copy.vibratoHz = this.vibratoHz;
        copy.vibratoDepth = this.vibratoDepth;
        copy.chorusMix = this.chorusMix;
        copy.bitcrush = this.bitcrush;
        copy.formantSemitones = this.formantSemitones;
        copy.whisper = this.whisper;
        copy.robot = this.robot;
        copy.pitchJump = this.pitchJump;
        copy.stutter = this.stutter;
        copy.harmony1Semitones = this.harmony1Semitones;
        copy.harmony2Semitones = this.harmony2Semitones;
        copy.harmonyMix = this.harmonyMix;
        copy.flangerHz = this.flangerHz;
        copy.flangerMix = this.flangerMix;
        copy.dropout = this.dropout;
        copy.hiss = this.hiss;
        copy.builtIn = false;
        copy.ownerProfileId = ownerProfileId;
        return copy;
    }

    /** True when every effect is neutral, i.e. the preset leaves the signal untouched. */
    public boolean isNeutral() {
        return pitchSemitones == 0.0 && gainDb == 0.0 && delayMs == 0
                && delayMix == 0.0 && reverbMix == 0.0 && distortion == 0.0
                && lowCutHz == 0.0 && highCutHz == 0.0 && ringModMix == 0.0 && tremoloDepth == 0.0
                && vibratoDepth == 0.0 && chorusMix == 0.0 && bitcrush == 0.0
                && formantSemitones == 0.0 && whisper == 0.0 && robot == 0.0 && pitchJump == 0.0 && stutter == 0.0
                && harmonyMix == 0.0 && flangerMix == 0.0 && dropout == 0.0 && hiss == 0.0;
    }

    // ---- fluent setters for concise construction (seed data, tests) ----

    public VoicePreset withPitch(double semitones) {
        this.pitchSemitones = semitones;
        return this;
    }

    public VoicePreset withGain(double db) {
        this.gainDb = db;
        return this;
    }

    public VoicePreset withDelay(int ms, double feedback, double mix) {
        this.delayMs = ms;
        this.delayFeedback = feedback;
        this.delayMix = mix;
        return this;
    }

    public VoicePreset withReverb(double mix) {
        this.reverbMix = mix;
        return this;
    }

    public VoicePreset withDistortion(double amount) {
        this.distortion = amount;
        return this;
    }

    /** Band limit: removes lows below {@code lowCutHz} and highs above {@code highCutHz} (0 = no limit). */
    public VoicePreset withBand(double lowCutHz, double highCutHz) {
        this.lowCutHz = lowCutHz;
        this.highCutHz = highCutHz;
        return this;
    }

    public VoicePreset withRingMod(double hz, double mix) {
        this.ringModHz = hz;
        this.ringModMix = mix;
        return this;
    }

    public VoicePreset withTremolo(double hz, double depth) {
        this.tremoloHz = hz;
        this.tremoloDepth = depth;
        return this;
    }

    public VoicePreset withVibrato(double hz, double depth) {
        this.vibratoHz = hz;
        this.vibratoDepth = depth;
        return this;
    }

    public VoicePreset withChorus(double mix) {
        this.chorusMix = mix;
        return this;
    }

    public VoicePreset withBitcrush(double amount) {
        this.bitcrush = amount;
        return this;
    }

    /** Timbre shift in semitones: + smaller head (child, woman), − bigger (man, giant). Independent of pitch. */
    public VoicePreset withFormant(double semitones) {
        this.formantSemitones = semitones;
        return this;
    }

    public VoicePreset withWhisper(double amount) {
        this.whisper = amount;
        return this;
    }

    public VoicePreset withRobot(double amount) {
        this.robot = amount;
        return this;
    }

    /** Random pitch jumps of up to {@code semitones}. */
    public VoicePreset withPitchJump(double semitones) {
        this.pitchJump = semitones;
        return this;
    }

    public VoicePreset withStutter(double amount) {
        this.stutter = amount;
        return this;
    }

    /** Extra copies of the voice shifted by these intervals (0 = no such voice). */
    public VoicePreset withHarmony(double firstSemitones, double secondSemitones, double mix) {
        this.harmony1Semitones = firstSemitones;
        this.harmony2Semitones = secondSemitones;
        this.harmonyMix = mix;
        return this;
    }

    public VoicePreset withFlanger(double rateHz, double mix) {
        this.flangerHz = rateHz;
        this.flangerMix = mix;
        return this;
    }

    public VoicePreset withDropout(double amount) {
        this.dropout = amount;
        return this;
    }

    public VoicePreset withHiss(double level) {
        this.hiss = level;
        return this;
    }

    public VoicePreset withDescription(String description) {
        this.description = description;
        return this;
    }

    // ---- getters / setters ----

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public VoiceCategory getCategory() {
        return category;
    }

    public void setCategory(VoiceCategory category) {
        this.category = category;
    }

    public double getPitchSemitones() {
        return pitchSemitones;
    }

    public void setPitchSemitones(double pitchSemitones) {
        this.pitchSemitones = pitchSemitones;
    }

    public double getGainDb() {
        return gainDb;
    }

    public void setGainDb(double gainDb) {
        this.gainDb = gainDb;
    }

    public int getDelayMs() {
        return delayMs;
    }

    public void setDelayMs(int delayMs) {
        this.delayMs = delayMs;
    }

    public double getDelayFeedback() {
        return delayFeedback;
    }

    public void setDelayFeedback(double delayFeedback) {
        this.delayFeedback = delayFeedback;
    }

    public double getDelayMix() {
        return delayMix;
    }

    public void setDelayMix(double delayMix) {
        this.delayMix = delayMix;
    }

    public double getReverbMix() {
        return reverbMix;
    }

    public void setReverbMix(double reverbMix) {
        this.reverbMix = reverbMix;
    }

    public double getDistortion() {
        return distortion;
    }

    public void setDistortion(double distortion) {
        this.distortion = distortion;
    }

    public double getLowCutHz() {
        return lowCutHz;
    }

    public void setLowCutHz(double lowCutHz) {
        this.lowCutHz = lowCutHz;
    }

    public double getHighCutHz() {
        return highCutHz;
    }

    public void setHighCutHz(double highCutHz) {
        this.highCutHz = highCutHz;
    }

    public double getRingModHz() {
        return ringModHz;
    }

    public void setRingModHz(double ringModHz) {
        this.ringModHz = ringModHz;
    }

    public double getRingModMix() {
        return ringModMix;
    }

    public void setRingModMix(double ringModMix) {
        this.ringModMix = ringModMix;
    }

    public double getTremoloHz() {
        return tremoloHz;
    }

    public void setTremoloHz(double tremoloHz) {
        this.tremoloHz = tremoloHz;
    }

    public double getTremoloDepth() {
        return tremoloDepth;
    }

    public void setTremoloDepth(double tremoloDepth) {
        this.tremoloDepth = tremoloDepth;
    }

    public double getVibratoHz() {
        return vibratoHz;
    }

    public void setVibratoHz(double vibratoHz) {
        this.vibratoHz = vibratoHz;
    }

    public double getVibratoDepth() {
        return vibratoDepth;
    }

    public void setVibratoDepth(double vibratoDepth) {
        this.vibratoDepth = vibratoDepth;
    }

    public double getChorusMix() {
        return chorusMix;
    }

    public void setChorusMix(double chorusMix) {
        this.chorusMix = chorusMix;
    }

    public double getBitcrush() {
        return bitcrush;
    }

    public void setBitcrush(double bitcrush) {
        this.bitcrush = bitcrush;
    }

    public double getFormantSemitones() {
        return formantSemitones;
    }

    public void setFormantSemitones(double formantSemitones) {
        this.formantSemitones = formantSemitones;
    }

    public double getWhisper() {
        return whisper;
    }

    public void setWhisper(double whisper) {
        this.whisper = whisper;
    }

    public double getRobot() {
        return robot;
    }

    public void setRobot(double robot) {
        this.robot = robot;
    }

    public double getPitchJump() {
        return pitchJump;
    }

    public void setPitchJump(double pitchJump) {
        this.pitchJump = pitchJump;
    }

    public double getStutter() {
        return stutter;
    }

    public void setStutter(double stutter) {
        this.stutter = stutter;
    }

    public double getHarmony1Semitones() {
        return harmony1Semitones;
    }

    public void setHarmony1Semitones(double harmony1Semitones) {
        this.harmony1Semitones = harmony1Semitones;
    }

    public double getHarmony2Semitones() {
        return harmony2Semitones;
    }

    public void setHarmony2Semitones(double harmony2Semitones) {
        this.harmony2Semitones = harmony2Semitones;
    }

    public double getHarmonyMix() {
        return harmonyMix;
    }

    public void setHarmonyMix(double harmonyMix) {
        this.harmonyMix = harmonyMix;
    }

    public double getFlangerHz() {
        return flangerHz;
    }

    public void setFlangerHz(double flangerHz) {
        this.flangerHz = flangerHz;
    }

    public double getFlangerMix() {
        return flangerMix;
    }

    public void setFlangerMix(double flangerMix) {
        this.flangerMix = flangerMix;
    }

    public double getDropout() {
        return dropout;
    }

    public void setDropout(double dropout) {
        this.dropout = dropout;
    }

    public double getHiss() {
        return hiss;
    }

    public void setHiss(double hiss) {
        this.hiss = hiss;
    }

    public boolean isBuiltIn() {
        return builtIn;
    }

    public void setBuiltIn(boolean builtIn) {
        this.builtIn = builtIn;
    }

    public Long getOwnerProfileId() {
        return ownerProfileId;
    }

    public void setOwnerProfileId(Long ownerProfileId) {
        this.ownerProfileId = ownerProfileId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof VoicePreset other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        // Constant per class: stays stable when an id is assigned after insert.
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "VoicePreset{id=" + id + ", name='" + name + "', category=" + category
                + ", pitch=" + pitchSemitones + ", gainDb=" + gainDb
                + ", delayMs=" + delayMs + ", builtIn=" + builtIn + '}';
    }
}
