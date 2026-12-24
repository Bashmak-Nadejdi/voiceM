-- =====================================================================
-- Built-in voice presets: the catalog shipped with the app.
-- Runs on every start (when db.seed-default-presets=true) and is idempotent:
-- new built-ins are inserted, existing ones (matched by name) get the shipped
-- parameters, and built-ins no longer shipped are removed. Built-ins are
-- read-only for users, so nothing user-made is touched.
-- formant_semitones is the timbre the listener hears, independent of pitch:
-- pitch +6 / formant +3 is a woman, pitch +12 / formant +12 is a chipmunk.
-- =====================================================================

DROP TABLE IF EXISTS temp.builtin_seed;

CREATE TEMP TABLE builtin_seed (
    name TEXT,
    description TEXT,
    category TEXT,
    pitch_semitones REAL,
    formant_semitones REAL,
    gain_db REAL,
    delay_ms INTEGER,
    delay_feedback REAL,
    delay_mix REAL,
    reverb_mix REAL,
    distortion REAL,
    low_cut_hz REAL,
    high_cut_hz REAL,
    ring_mod_hz REAL,
    ring_mod_mix REAL,
    tremolo_hz REAL,
    tremolo_depth REAL,
    vibrato_hz REAL,
    vibrato_depth REAL,
    chorus_mix REAL,
    bitcrush REAL,
    whisper REAL,
    robot REAL,
    pitch_jump REAL,
    stutter REAL,
    harmony_1_semitones REAL,
    harmony_2_semitones REAL,
    harmony_mix REAL,
    flanger_hz REAL,
    flanger_mix REAL,
    dropout REAL,
    hiss REAL
);

-- "Базовые": the first catalog, recipes based on open-source voice changers, tuned for this engine.
-- columns: name, description, category, pitch, formant, gain, dly, fb, mix, rev, dist, lowcut, hicut, ring, rmix, trem, tdep, vib, vdep, chor, crush, whisper, robot, jump, stutter, harm1, harm2, hmix, flanger, fmix, dropout, hiss
INSERT INTO builtin_seed VALUES
    ('Хор бурундуков', 'Три писклявых бурундука поют аккордом', 'BASIC', 12, 12, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 4, 7, 0.5, 0, 0, 0, 0),
    ('Пьяный', 'Голос плывёт, а слова догоняют друг друга', 'BASIC', -1, -1, 0, 140, 0.2, 0.2, 0, 0, 0, 0, 0, 0, 0, 0, 1.2, 1, 0.15, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Мутант', 'Голос корёжит и мотает во все стороны', 'BASIC', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 1, 0.3, 0, 0, 0, 4, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Сломанный робот', 'Робот искрит, заикается и вот-вот развалится', 'BASIC', 0, 0, 3, 6, 0.55, 0.5, 0, 0, 0, 0, 55, 1, 0, 0, 6, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0),
    ('Гелиевый робот', 'Робот надышался гелием', 'BASIC', 9, 9, 0, 4, 0.4, 0.5, 0, 0, 0, 0, 70, 0.7, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Глюк', 'Голос глючит, как зависшая игра', 'BASIC', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 15, 0.2, 0, 0, 8, 0.25, 0, 0.5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Пчелиный рой', 'Жужжит, как улей', 'BASIC', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 110, 0.4, 20, 0.4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Мультяшка', 'Мультяшный голосок', 'BASIC', 8, 8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Бурундук', 'Быстрый писклявый бурундук', 'BASIC', 10, 10, 0, 0, 0, 0, 0, 0, 150, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Гремлин', 'Мелкая злобная пакость', 'BASIC', 6, 6, 0, 0, 0, 0, 0, 0.1, 0, 0, 90, 0.15, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Инопланетянин', 'Переливающийся голос с другой планеты', 'BASIC', 3, 3, 0, 0, 0, 0, 0, 0, 0, 0, 250, 0.3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1.5, 0.4, 0, 0),
    ('Пришелец с эхом', 'Звенящий пришелец из летающей тарелки', 'BASIC', 5, 5, 0, 120, 0.4, 0.3, 0, 0, 0, 0, 180, 0.5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Слоу-мо', 'Замедленная съёмка: голос тянется и басит', 'BASIC', -10, -9, 0, 0, 0, 0, 0.4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Дуэт с собой', 'Ты и твой бас на октаву ниже', 'BASIC', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -12, 0, 0.5, 0, 0, 0, 0),
    ('Оперный певец', 'Вибрато на весь зал', 'BASIC', 0, 0, 0, 0, 0, 0, 0.4, 0, 0, 0, 0, 0, 0, 0, 5.5, 0.25, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Реактивный самолёт', 'Голос гудит, как взлетающий самолёт', 'BASIC', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.25, 0.9, 0, 0),
    ('Нервный', 'Голос дрожит от волнения', 'BASIC', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 7, 0.2, 7, 0.15, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Ломающийся голос', 'Подросток, у которого ломается голос', 'BASIC', 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 0.7, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Демон', 'Низкий адский рык с подголоском', 'BASIC', -8, -8, 0, 0, 0, 0, 0.35, 0.25, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -12, 0, 0.45, 0, 0, 0, 0),
    ('Одержимый', 'В тебе говорят сразу три голоса', 'BASIC', 0, 0, 0, 0, 0, 0, 0.4, 0, 0, 0, 60, 0.15, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -5, 4, 0.5, 0, 0, 0, 0),
    ('Дракон', 'Огромный огнедышащий дракон', 'BASIC', -10, -10, 0, 0, 0, 0, 0.35, 0.3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -5, 0, 0.4, 0, 0, 0, 0),
    ('Пират', 'Йо-хо-хо, хриплый пират', 'BASIC', -4, -4, 0, 0, 0, 0, 0.15, 0.15, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Плохая связь', 'Алло? Ты пропадаешь!', 'BASIC', 0, 0, 2, 0, 0, 0, 0, 0.1, 300, 3400, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.8, 0.2),
    ('Дешёвая гарнитура', 'Хрипит, как микрофон за 100 рублей', 'BASIC', 0, 0, 0, 0, 0, 0, 0, 0.5, 250, 3200, 0, 0, 0, 0, 0, 0, 0, 0.65, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Космонавт', 'Голос из шлема скафандра', 'BASIC', 0, 0, 3, 18, 0.5, 0.4, 0, 0, 800, 2200, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    ('Киберпанк', 'Перегруженный голос из будущего', 'BASIC', 0, 0, -2, 0, 0, 0, 0, 0.7, 150, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

-- remove built-ins that are no longer shipped
DELETE FROM voice_presets
WHERE is_built_in = 1
  AND name NOT IN (SELECT name FROM temp.builtin_seed);

-- refresh built-ins that already exist
UPDATE voice_presets
SET description       = s.description,
    category          = s.category,
    pitch_semitones   = s.pitch_semitones,
    formant_semitones = s.formant_semitones,
    gain_db           = s.gain_db,
    delay_ms          = s.delay_ms,
    delay_feedback    = s.delay_feedback,
    delay_mix         = s.delay_mix,
    reverb_mix        = s.reverb_mix,
    distortion        = s.distortion,
    low_cut_hz        = s.low_cut_hz,
    high_cut_hz       = s.high_cut_hz,
    ring_mod_hz       = s.ring_mod_hz,
    ring_mod_mix      = s.ring_mod_mix,
    tremolo_hz        = s.tremolo_hz,
    tremolo_depth     = s.tremolo_depth,
    vibrato_hz        = s.vibrato_hz,
    vibrato_depth     = s.vibrato_depth,
    chorus_mix        = s.chorus_mix,
    bitcrush          = s.bitcrush,
    whisper           = s.whisper,
    robot             = s.robot,
    pitch_jump        = s.pitch_jump,
    stutter           = s.stutter,
    harmony_1_semitones = s.harmony_1_semitones,
    harmony_2_semitones = s.harmony_2_semitones,
    harmony_mix       = s.harmony_mix,
    flanger_hz        = s.flanger_hz,
    flanger_mix       = s.flanger_mix,
    dropout           = s.dropout,
    hiss              = s.hiss
FROM temp.builtin_seed AS s
WHERE voice_presets.is_built_in = 1
  AND voice_presets.name = s.name COLLATE NOCASE;

-- add built-ins that are missing
INSERT INTO voice_presets (name, description, category, pitch_semitones, formant_semitones, gain_db, delay_ms, delay_feedback, delay_mix, reverb_mix, distortion, low_cut_hz, high_cut_hz, ring_mod_hz, ring_mod_mix, tremolo_hz, tremolo_depth, vibrato_hz, vibrato_depth, chorus_mix, bitcrush, whisper, robot, pitch_jump, stutter, harmony_1_semitones, harmony_2_semitones, harmony_mix, flanger_hz, flanger_mix, dropout, hiss, is_built_in)
SELECT name, description, category, pitch_semitones, formant_semitones, gain_db, delay_ms, delay_feedback, delay_mix, reverb_mix, distortion, low_cut_hz, high_cut_hz, ring_mod_hz, ring_mod_mix, tremolo_hz, tremolo_depth, vibrato_hz, vibrato_depth, chorus_mix, bitcrush, whisper, robot, pitch_jump, stutter, harmony_1_semitones, harmony_2_semitones, harmony_mix, flanger_hz, flanger_mix, dropout, hiss, 1
FROM temp.builtin_seed AS s
WHERE NOT EXISTS (SELECT 1 FROM voice_presets v
                  WHERE v.is_built_in = 1 AND v.name = s.name COLLATE NOCASE);

DROP TABLE temp.builtin_seed;
