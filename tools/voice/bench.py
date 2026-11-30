"""Generates candidate character voices with a local, free engine (development machine only; nothing here ships in the app).

    set HF_HOME=D:\\MultiLingo\\.tools\\voice\\hf
    .tools/voice/.venv/Scripts/python tools/voice/bench.py design|lines qwen|voxcpm
    .tools/voice/.venv/Scripts/python tools/voice/judge.py          # measures what was made

design: three candidate recordings per character from its description (voices.json).
lines:  the same speaker says the test lines, from the candidate that judge.py chose (chosen.json).
Output: qa-evidence/voices/ (git-ignored).
"""
import json
import sys
import time
from pathlib import Path

try:
    import librosa
    import numpy as np
    import soundfile as sf
    import torch
except ImportError:  # the page needs only the texts
    pass

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "qa-evidence" / "voices"
VOICES = json.loads((Path(__file__).parent / "voices.json").read_text(encoding="utf-8"))["voices"]
DEMO = "Bonjour ! Enchanté de vous rencontrer. Vous allez bien ? Moi, je voudrais un café et un croissant, s'il vous plaît. Merci beaucoup, et à bientôt !"
# Short words, a question, liaisons, nasal vowels, u/ou, numbers, a long sentence; then the other supported languages.
LINES = {
    "fr1": ("French", "Bonsoir, comment allez-vous ?"), "fr2": ("French", "Un bon vin blanc, ça coûte combien ?"),
    "fr3": ("French", "Tu es sûr que c'est au bout de la rue, à gauche ?"), "fr4": ("French", "Les enfants ont acheté deux ananas et trois oranges au marché."),
    "fr5": ("French", "Je suis désolé, le train de dix-huit heures vingt est en retard, il faudra attendre un quart d'heure."),
    "fr6": ("French", "Merci"), "fr7": ("French", "S'il te plaît"),
    "en1": ("English", "Good morning! Would you like something to drink before we start the lesson?"),
    "es1": ("Spanish", "Buenos días, ¿le gustaría tomar un café conmigo esta tarde?"),
    "de1": ("German", "Guten Morgen! Möchten Sie einen Kaffee und ein Brötchen?"),
}
# Exact model versions, so a voice can be made again and never changes because a model was updated.
MODELS = {"design": ("Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign", "5ecdb67327fd37bb2e042aab12ff7391903235d3"), "base": ("Qwen/Qwen3-TTS-12Hz-1.7B-Base", "fd4b254389122332181a7c3db7f27e918eec64e3"),
          "voxcpm": ("openbmb/VoxCPM2", "7936080b41163874f38610f46f438e2c0757f9fd")}
SEEDS = (11, 22, 33, 44, 55)


def local(key):
    from huggingface_hub import snapshot_download
    return snapshot_download(MODELS[key][0], revision=MODELS[key][1], local_files_only=True)


def seed(n):
    torch.manual_seed(n)
    torch.cuda.manual_seed_all(n)
    np.random.seed(n)


def save(path, wav, sr, t0, log):
    path.parent.mkdir(parents=True, exist_ok=True)
    wav = np.asarray(wav, dtype=np.float32).squeeze()
    sf.write(path, wav, sr)
    log[path.relative_to(OUT).as_posix()] = {"gen_s": round(time.time() - t0, 2), "audio_s": round(len(wav) / sr, 2), "sr": sr}


def main():
    mode, engine = sys.argv[1], sys.argv[2]
    log_file = OUT / f"log-{engine}-{mode}.json"
    log = {}
    t0 = time.time()
    torch.cuda.reset_peak_memory_stats()
    if engine == "qwen":
        from qwen_tts import Qwen3TTSModel
        m = Qwen3TTSModel.from_pretrained(local("design" if mode == "design" else "base"), device_map="cuda:0", dtype=torch.bfloat16, attn_implementation="sdpa")
    else:
        from voxcpm import VoxCPM
        m = VoxCPM.from_pretrained(local("voxcpm"), load_denoiser=False, optimize=False)
    log["load_s"] = round(time.time() - t0, 1)
    chosen = json.loads((OUT / "chosen.json").read_text()) if mode != "design" else {}
    for c, v in VOICES.items():
        if mode == "design":
            for s in SEEDS:
                if (OUT / engine / f"{c}-design-{s}.wav").exists():
                    continue
                seed(s); t = time.time()
                if engine == "qwen":
                    w, sr = m.generate_voice_design(text=DEMO, instruct=v["design"], language="French")
                    w = w[0]
                else:
                    w, sr = m.generate(text=f"({v['design']}){DEMO}", cfg_value=2.0, inference_timesteps=10), m.tts_model.sample_rate
                save(OUT / engine / f"{c}-design-{s}.wav", w, sr, t, log)
                print(engine, c, s, log[f"{engine}/{c}-design-{s}.wav"], flush=True)
            continue
        ref = OUT / engine / chosen[engine][c]
        if engine == "qwen":
            prompt = m.create_voice_clone_prompt(ref_audio=str(ref), ref_text=DEMO)
        for k, (lang, text) in LINES.items():
            t = time.time()
            for n in (7, 8, 9):  # quality gate: a clip without a voice in it (whispered, empty) is made again
                seed(n)
                if engine == "qwen":
                    w, sr = m.generate_voice_clone(text=text, language=lang, voice_clone_prompt=prompt)
                    w = w[0]
                else:
                    w, sr = m.generate(text=text, prompt_wav_path=str(ref), prompt_text=DEMO, reference_wav_path=str(ref), cfg_value=2.0, inference_timesteps=10), m.tts_model.sample_rate
                y = librosa.resample(np.asarray(w, dtype=np.float32).squeeze(), orig_sr=sr, target_sr=16000)
                if len(y) > 2048 and np.mean(librosa.pyin(y, fmin=55, fmax=600, sr=16000)[1]) > .15:
                    break
                print("  rejected", c, k, "seed", n, flush=True)
            else:
                print("  NO GOOD TAKE", c, k, flush=True)
            save(OUT / engine / f"{c}-{k}.wav", w, sr, t, log)
        print(engine, c, "lines done", flush=True)
    log["peak_vram_gb"] = round(torch.cuda.max_memory_allocated() / 2**30, 2)
    log_file.write_text(json.dumps(log, indent=1))
    print(json.dumps({k: v for k, v in log.items() if not isinstance(v, dict)}))


if __name__ == "__main__":
    main()
