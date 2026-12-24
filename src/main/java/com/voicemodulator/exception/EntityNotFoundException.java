package com.voicemodulator.exception;

/** Thrown when an entity looked up by id (or another key) does not exist. */
public class EntityNotFoundException extends VoiceModException {

    private static final long serialVersionUID = 1L;

    private final String entityType;
    private final transient Object key;

    public EntityNotFoundException(String entityType, Object key) {
        super(entityType + " not found: " + key);
        this.entityType = entityType;
        this.key = key;
    }

    public String getEntityType() {
        return entityType;
    }

    public Object getKey() {
        return key;
    }
}
