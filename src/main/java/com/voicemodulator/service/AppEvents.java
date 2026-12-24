package com.voicemodulator.service;

import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoicePreset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Minimal synchronous event dispatcher shared by the services.
 * A failing listener is logged and does not prevent others from being notified
 * nor roll back the operation that triggered the event.
 */
public class AppEvents {

    private static final Logger log = LoggerFactory.getLogger(AppEvents.class);

    private final List<AppEventListener> listeners = new CopyOnWriteArrayList<>();

    public void addListener(AppEventListener listener) {
        listeners.add(listener);
    }

    public void removeListener(AppEventListener listener) {
        listeners.remove(listener);
    }

    void fireActiveProfileChanged(UserProfile profile) {
        dispatch("onActiveProfileChanged", l -> l.onActiveProfileChanged(profile));
    }

    void fireSettingsChanged(AppSettings settings) {
        dispatch("onSettingsChanged", l -> l.onSettingsChanged(settings));
    }

    void fireActivePresetChanged(long profileId, VoicePreset preset) {
        dispatch("onActivePresetChanged", l -> l.onActivePresetChanged(profileId, preset));
    }

    private void dispatch(String event, Consumer<AppEventListener> call) {
        for (AppEventListener l : listeners) {
            try {
                call.accept(l);
            } catch (RuntimeException e) {
                log.error("Listener {} failed handling {}", l, event, e);
            }
        }
    }
}
