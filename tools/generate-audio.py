"""Original synthetic, seamlessly loopable offline placeholders; no source media copied."""
from pathlib import Path
import wave
import numpy as np

SR = 22050
SECONDS = 8
N = SR * SECONDS
t = np.arange(N) / SR
rng = np.random.default_rng(260106)
out = Path(__file__).resolve().parents[1] / "app/src/main/res/raw"
out.mkdir(parents=True, exist_ok=True)

def noise(power=0, low=20, high=9000):
    freq = np.fft.rfftfreq(N, 1 / SR)
    phase = rng.uniform(0, 2 * np.pi, len(freq))
    scale = np.where((freq >= low) & (freq <= high), np.maximum(freq, 1) ** (-power / 2), 0)
    x = np.fft.irfft(scale * np.exp(1j * phase), n=N)
    return x / max(np.std(x), 1e-9)

def sine(hz):
    return np.sin(2 * np.pi * (round(hz * SECONDS) / SECONDS) * t)

def pulses(hz, count=8, decay=18):
    x = np.zeros(N)
    for i in range(count):
        dt = (t - i * SECONDS / count) % SECONDS
        x += np.sin(2 * np.pi * hz * dt) * np.exp(-decay * dt)
    return x

pink = noise(1)
brown = noise(2, high=2500)
white = noise(0)
rain = noise(.4, low=140, high=7000)
tracks = {
    "rain_light": rain * .42 + pulses(1300, 27, 95) * .12,
    "rain_roof": rain * .55 + pulses(780, 37, 85) * .2,
    "thunder": rain * .4 + brown * (.24 + .18 * sine(.25)),
    "forest": pink * .22 + (sine(2400) + sine(2800)) * (.03 + .025 * sine(1)),
    "birds": pink * .12 + sine(2100) * np.maximum(sine(1), 0) ** 10 * .4,
    "wind": brown * (.45 + .18 * sine(.25)) + pink * .12,
    "fire": brown * .3 + pulses(510, 53, 110) * .32 + white * .035,
    "waves": pink * (.32 + .28 * sine(.25)) + brown * .18,
    "stream": rain * .26 + pulses(420, 19, 30) * .28,
    "waterfall": pink * .36 + rain * .45,
    "crickets": sine(3800) * np.maximum(sine(3), 0) ** 5 * .4 + pink * .1,
    "piano": sum(pulses(h, 2, 1.8) * a for h, a in [(261.625, .4), (329.625, .22), (392, .24), (523.25, .12)]),
    "flute": (sine(523.25) * .35 + sine(1046.5) * .05) * (.65 + .15 * sine(.25)),
    "singing_bowl": pulses(432, 1, .65) * .5 + pulses(866, 1, 1.1) * .12,
    "bell": pulses(660, 2, 2) * .4 + pulses(1321.125, 2, 3) * .14,
    "chimes": pulses(880, 3, 2) * .3 + pulses(1174.625, 4, 2.2) * .2 + pulses(1568, 2, 2) * .12,
    "white_noise": white * .38,
    "pink_noise": pink * .38,
    "brown_noise": brown * .38,
    "city": brown * .3 + sine(60) * .05 + pulses(240, 8, 3) * .05,
    "keyboard": pulses(1200, 31, 180) * .4 + white * .03,
    "fan": brown * .26 + sine(120) * .08 + pink * .18,
}
for name, x in tracks.items():
    x = x / max(np.max(np.abs(x)), 1) * .68
    with wave.open(str(out / f"{name}.wav"), "wb") as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR)
        f.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes())
for name, beat in [("alpha", 10), ("beta", 20), ("gamma", 40), ("delta", 2), ("theta", 6)]:
    # Stereo frequency differences; no health or therapeutic efficacy claims.
    x = np.stack([sine(200), sine(200 + beat)], axis=1) * .2
    with wave.open(str(out / f"{name}.wav"), "wb") as f:
        f.setnchannels(2); f.setsampwidth(2); f.setframerate(SR)
        f.writeframes((x * 32767).astype('<i2').tobytes())
print(f"Created {len(tracks) + 5} original PCM WAV placeholders in {out}")
