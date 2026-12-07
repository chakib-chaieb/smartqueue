"""Builds the narrated SmartQueue demo video (MP4 with French voice-over and subtitles).

Steps
  1. Synthesise each narration sentence with the Windows French voice (SAPI, "Microsoft Hortense Desktop").
  2. Open demo.html in Edge (Playwright + Chrome DevTools screencast); the page performs the whole scenario,
     waits for each sentence's duration, and reports the time at which every sentence started.
  3. Place the sentences on a timeline (silence + clips) to build the voice track.
  4. Combine the captured frames and the voice with ffmpeg (from imageio-ffmpeg) -> MP4, and write the SRT subtitles.
     (The subtitles are also burned into the picture by demo.html.)

Requirements: SmartQueue running in demo mode on http://localhost:8090 (run.cmd), then:
    pip install playwright imageio-ffmpeg
    python demo/make_video.py
"""
import base64
import json
import os
import shutil
import subprocess
import sys
import wave
from pathlib import Path

import imageio_ffmpeg
from playwright.sync_api import sync_playwright

HERE = Path(__file__).resolve().parent
NARRATION = HERE.parent / 'src' / 'main' / 'resources' / 'static' / 'demo' / 'narration.json'
BUILD = HERE / 'build'
FRAMES = BUILD / 'frames'
URL = os.environ.get('SQ_URL', 'http://localhost:8090')
VOICE = 'Microsoft Hortense Desktop'
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()


def synthesise(sid, text):
    out = BUILD / f'{sid}.wav'
    env = dict(os.environ, DEMO_TEXT=text, DEMO_OUT=str(out), DEMO_VOICE=VOICE)
    script = ("Add-Type -AssemblyName System.Speech;"
              "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer;"
              "$s.SelectVoice($env:DEMO_VOICE); $s.Rate = 0;"
              "$s.SetOutputToWaveFile($env:DEMO_OUT); $s.Speak($env:DEMO_TEXT); $s.Dispose()")
    subprocess.run(['powershell', '-NoProfile', '-Command', script], env=env, check=True)
    return out


def wav_info(path):
    with wave.open(str(path), 'rb') as w:
        return w.getframerate(), w.getnchannels(), w.getsampwidth(), w.getnframes()


def fmt_srt(seconds):
    ms = int(round(seconds * 1000))
    return f'{ms // 3600000:02d}:{ms // 60000 % 60:02d}:{ms // 1000 % 60:02d},{ms % 1000:03d}'


def main():
    BUILD.mkdir(exist_ok=True)
    shutil.rmtree(FRAMES, ignore_errors=True)
    FRAMES.mkdir()
    narration = json.loads(NARRATION.read_text(encoding='utf-8'))

    print('1/4 voice synthesis')
    wavs, audio_ms = {}, {}
    for sid, text in narration.items():
        p = synthesise(sid, text)
        rate, ch, sw, n = wav_info(p)
        wavs[sid] = p
        audio_ms[sid] = int(n / rate * 1000)
        print(f'   {sid}: {audio_ms[sid] / 1000:.1f}s')
    rate, ch, sw, _ = wav_info(next(iter(wavs.values())))

    print('2/4 recording the demo in Edge')
    frames = []   # (timestamp in seconds, path)
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel='msedge', headless=True)
        ctx = browser.new_context(viewport={'width': 1920, 'height': 1080}, device_scale_factor=1)
        ctx.add_init_script('window.__AUDIO_MS = ' + json.dumps(audio_ms))
        page = ctx.new_page()
        cdp = ctx.new_cdp_session(page)

        def on_frame(p):
            path = FRAMES / f'f{len(frames):06d}.jpg'
            path.write_bytes(base64.b64decode(p['data']))
            frames.append((p['metadata']['timestamp'], path))
            cdp.send('Page.screencastFrameAck', {'sessionId': p['sessionId']})

        cdp.on('Page.screencastFrame', on_frame)
        cdp.send('Page.startScreencast', {'format': 'jpeg', 'quality': 80, 'maxWidth': 1920, 'maxHeight': 1080, 'everyNthFrame': 1})
        page.goto(f'{URL}/demo.html?auto', wait_until='load')
        page.wait_for_function('window.__done === true || window.__error', timeout=600_000)
        err = page.evaluate('window.__error || null')
        if err:
            raise SystemExit('demo failed: ' + err)
        t0 = page.evaluate('window.__t0Epoch') / 1000.0
        cues = page.evaluate('window.__cues')
        total = page.evaluate('window.__durationMs') / 1000.0
        page.wait_for_timeout(1500)
        cdp.send('Page.stopScreencast')
        browser.close()
    # Screencast timestamps can jump backwards by a few milliseconds: put the frames in chronological order,
    # otherwise the frame durations add up to more than the real recording time (voice would drift ahead of the picture).
    frames.sort(key=lambda f: f[0])
    first_ts, last_ts = frames[0][0], frames[-1][0]
    offset = t0 - first_ts                       # video time zero = first captured frame
    video_len = last_ts - first_ts + 1.0
    print(f'   {len(frames)} frames, video {video_len:.1f}s, scenario {total:.1f}s, offset {offset:.2f}s')

    print('3/4 voice track')
    frame_bytes = sw * ch
    track = bytearray(int((video_len + 1.0) * rate) * frame_bytes)
    srt = []
    for i, c in enumerate(cues):
        start = offset + c['start'] / 1000.0
        with wave.open(str(wavs[c['id']]), 'rb') as w:
            data = w.readframes(w.getnframes())
        pos = int(start * rate) * frame_bytes
        track[pos:pos + len(data)] = data[:max(0, len(track) - pos)]
        end = (offset + cues[i + 1]['start'] / 1000.0 - 0.08) if i + 1 < len(cues) else start + audio_ms[c['id']] / 1000.0 + 0.5
        srt.append(f"{i + 1}\n{fmt_srt(start)} --> {fmt_srt(end)}\n{c['text']}\n")
    voice = BUILD / 'voice.wav'
    with wave.open(str(voice), 'wb') as w:
        w.setnchannels(ch); w.setsampwidth(sw); w.setframerate(rate); w.writeframes(bytes(track))
    (HERE / 'sous-titres-fr.srt').write_text('\n'.join(srt), encoding='utf-8')

    print('4/4 MP4 assembly')
    lst = BUILD / 'frames.txt'
    with lst.open('w', encoding='utf-8') as f:
        for i, (ts, path) in enumerate(frames):
            dur = (frames[i + 1][0] - ts) if i + 1 < len(frames) else 1.0
            f.write(f"file '{path.as_posix()}'\nduration {max(dur, 0.001):.4f}\n")
        f.write(f"file '{frames[-1][1].as_posix()}'\n")
    out = HERE / 'SmartQueue_demo.mp4'
    subprocess.run([FFMPEG, '-y', '-loglevel', 'error', '-f', 'concat', '-safe', '0', '-i', str(lst), '-i', str(voice),
                    '-map', '0:v', '-map', '1:a', '-vf', 'fps=30,format=yuv420p', '-c:v', 'libx264', '-preset', 'medium', '-crf', '23',
                    '-c:a', 'aac', '-b:a', '160k', '-shortest', '-movflags', '+faststart', str(out)], check=True)
    print(f'done: {out}  ({out.stat().st_size / 1e6:.1f} MB, about {video_len:.0f}s)')


if __name__ == '__main__':
    sys.exit(main())
