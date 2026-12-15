#!/usr/bin/env python3
"""生成电视端内置的循环圣诞背景音乐（WAV，16bit 单声道）。

直接运行：python scripts/generate_music.py
会写入 app/src/main/res/raw/ 下的三个 WAV 文件。
"""
import math
import os
import struct
import wave

SAMPLE_RATE = 22050
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "res", "raw")

# 将音名转换为频率（A4=440）
_NOTE_OFFSETS = {
    "C": -9, "C#": -8, "D": -7, "D#": -6, "E": -5, "F": -4, "F#": -3,
    "G": -2, "G#": -1, "A": 0, "A#": 1, "B": 2,
}


def note_freq(note):
    name = note[:-1]
    octave = int(note[-1])
    semitones = _NOTE_OFFSETS[name] + (octave - 4) * 12
    return 440.0 * (2.0 ** (semitones / 12.0))


def add_note(buf, note, start_sec, duration_sec, volume=0.30):
    freq = note_freq(note)
    start = int(start_sec * SAMPLE_RATE)
    count = int(duration_sec * SAMPLE_RATE)
    attack = max(1, int(0.008 * SAMPLE_RATE))
    release = max(1, int(0.07 * SAMPLE_RATE))
    for i in range(count):
        idx = start + i
        if idx < 0:
            continue
        if idx >= len(buf):
            break
        t = i / SAMPLE_RATE
        # 钟琴/八音盒式的音色：基频 + 泛音，按指数衰减
        decay = math.exp(-t / max(0.25, duration_sec * 0.65))
        env = decay
        if i < attack:
            env *= i / attack
        if i > count - release:
            env *= max(0.0, (count - i) / release)
        sample = (
            math.sin(2.0 * math.pi * freq * t)
            + 0.32 * math.sin(2.0 * math.pi * freq * 2.0 * t)
            + 0.11 * math.sin(2.0 * math.pi * freq * 3.0 * t)
        ) * volume * env
        buf[idx] += sample


def add_pad(buf, notes, start_sec, duration_sec, volume=0.045):
    """在旋律下面铺一层很轻的和弦，让循环更丰满。"""
    for note in notes:
        freq = note_freq(note)
        start = int(start_sec * SAMPLE_RATE)
        count = int(duration_sec * SAMPLE_RATE)
        for i in range(count):
            idx = start + i
            if idx < 0 or idx >= len(buf):
                continue
            t = i / SAMPLE_RATE
            env = min(1.0, i / (0.3 * SAMPLE_RATE)) * min(1.0, (count - i) / (0.4 * SAMPLE_RATE))
            buf[idx] += (math.sin(2.0 * math.pi * freq * t)
                         + 0.2 * math.sin(2.0 * math.pi * freq * 2.0 * t)) * volume * env


def build(melody, beat_seconds, chords=None, trailing_seconds=0.4):
    """melody: [(note or None, beats), ...]"""
    total_beats = sum(beats for _, beats in melody)
    total_seconds = total_beats * beat_seconds + trailing_seconds
    buf = [0.0] * int(total_seconds * SAMPLE_RATE)
    cursor = 0.0
    for note, beats in melody:
        duration = beats * beat_seconds
        if note:
            add_note(buf, note, cursor, duration)
        cursor += duration
    if chords:
        bar = beat_seconds * 3.0
        cursor = 0.0
        for chord in chords:
            if chord:
                add_pad(buf, chord, cursor, bar)
            cursor += bar
    # 轻微淡入淡出，避免循环接缝出现爆音
    fade = int(0.03 * SAMPLE_RATE)
    for i in range(min(fade, len(buf))):
        buf[i] *= i / fade
        buf[-1 - i] *= i / fade
    peak = max(1e-9, max(abs(v) for v in buf))
    scale = min(1.0, 0.92 / peak)
    return [v * scale for v in buf]


def write_wav(path, samples):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with wave.open(path, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(SAMPLE_RATE)
        frames = bytearray()
        for value in samples:
            value = max(-1.0, min(1.0, value))
            frames += struct.pack("<h", int(value * 32767))
        wav.writeframes(bytes(frames))


def jingle_bells():
    # Jingle Bells 的副歌旋律（近似）
    melody = [
        ("E4", 1), ("E4", 1), ("E4", 1), ("E4", 1), ("E4", 1), ("E4", 1),
        ("E4", 1), ("G4", 1), ("C4", 1), ("D4", 1), ("E4", 1.5),
        ("F4", 1), ("F4", 1), ("F4", 1), ("F4", 1), ("F4", 1),
        ("E4", 1), ("E4", 1), ("E4", 1), ("E4", 1), ("D4", 1), ("D4", 1),
        ("E4", 1), ("D4", 1), ("G4", 2),
        ("E4", 1), ("E4", 1), ("E4", 1), ("E4", 1), ("E4", 1), ("E4", 1),
        ("E4", 1), ("G4", 1), ("C4", 1), ("D4", 1), ("E4", 1.5),
        ("F4", 1), ("F4", 1), ("F4", 1), ("F4", 1), ("F4", 1),
        ("E4", 1), ("E4", 1), ("E4", 1), ("G4", 1), ("G4", 1),
        ("F4", 1), ("D4", 1), ("C4", 2),
    ]
    return build(melody, 0.36)


def silent_night():
    # Silent Night 的近似循环旋律，3/4 拍
    melody = [
        ("G4", 2), ("A4", 1), ("G4", 2), ("E4", 3),
        ("G4", 2), ("A4", 1), ("G4", 2), ("E4", 3),
        ("D4", 2), ("D4", 1), ("B3", 3),
        ("C4", 2), ("C4", 1), ("G4", 3),
        ("A4", 2), ("A4", 1), ("C5", 3),
        ("B4", 2), ("A4", 1), ("G4", 3),
        ("A4", 2), ("A4", 1), ("C5", 2), ("B4", 1), ("A4", 2),
        ("G4", 2), ("A4", 1), ("G4", 2), ("E4", 3),
    ]
    chords = [
        ("G3", "B3", "D4"), ("G3", "B3", "D4"), ("D3", "F#3", "A3"),
        ("C3", "E3", "G3"), ("F3", "A3", "C4"), ("G3", "B3", "D4"),
        ("F3", "A3", "C4"), ("G3", "B3", "D4"),
    ]
    return build(melody, 0.62, chords=chords)


def we_wish_you():
    # We Wish You a Merry Christmas 的近似旋律，带一点 3/4/4 混合感
    melody = [
        ("G4", 1), ("C4", 1), ("C4", 1), ("D4", 1), ("C4", 1), ("B3", 1), ("A3", 2),
        ("G4", 1), ("G4", 1), ("A4", 1), ("G4", 1), ("C4", 1), ("B3", 1), ("A3", 2),
        ("G4", 1), ("C4", 1), ("C4", 1), ("D4", 1), ("C4", 1), ("B3", 1), ("A3", 2),
        ("G4", 1), ("G4", 1), ("A4", 1), ("G4", 1), ("C4", 1), ("B3", 1), ("A3", 1), ("G3", 2),
        ("C4", 1), ("B3", 1), ("A3", 1), ("G4", 1), ("G4", 1), ("F4", 1),
        ("E4", 1), ("D4", 1), ("C4", 1), ("B3", 1), ("A3", 1), ("G3", 1),
    ]
    return build(melody, 0.40)


def main():
    jobs = {
        "jingle_bells": jingle_bells,
        "silent_night": silent_night,
        "we_wish_you": we_wish_you,
    }
    for name, builder in jobs.items():
        samples = builder()
        path = os.path.join(OUT_DIR, name + ".wav")
        write_wav(path, samples)
        print(f"{name}.wav: {len(samples) / SAMPLE_RATE:.1f}s, {os.path.getsize(path) / 1024:.0f} KB")


if __name__ == "__main__":
    main()
