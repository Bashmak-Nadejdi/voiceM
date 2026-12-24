/**
 * Audio core, independent of any UI.
 * <ul>
 *   <li>{@link com.voicemodulator.audio.AudioDevices} — input/output device enumeration;</li>
 *   <li>{@link com.voicemodulator.audio.VoiceEngine} — real-time mic → effects → output pipeline;</li>
 *   <li>{@link com.voicemodulator.audio.SoundPlayer} — overlapping soundboard playback;</li>
 *   <li>{@code dsp} — {@link com.voicemodulator.audio.dsp.AudioEffect} hook, built-in effects
 *       (pitch, gain, delay, distortion, reverb) and the preset → effect chain mapper.</li>
 * </ul>
 * Java Sound implementations: {@code JavaSoundDevices}, {@code JavaSoundVoiceEngine}, {@code JavaSoundPlayer}.
 */
package com.voicemodulator.audio;
