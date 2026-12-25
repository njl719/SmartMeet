#!/usr/bin/env python3
"""
Local Whisper transcription bridge invoked by SmartMeet Java backend.
Supports faster-whisper (preferred) and openai-whisper, returning UTF-8 JSON on stdout.
"""
import argparse
import json
import os
import sys
import wave


def emit(payload: dict, exit_code: int = 0) -> None:
    if payload.get("ok") and payload.get("language", "").startswith("zh"):
        try:
            from opencc import OpenCC
        except ImportError:
            print("OpenCC unavailable. Retaining Whisper spelling.", file=sys.stderr)
        else:
            converter = OpenCC("t2s")
            payload["text"] = converter.convert(payload["text"])
            for segment in payload["segments"]:
                segment["text"] = converter.convert(segment["text"])
    sys.stdout.write(json.dumps(payload, ensure_ascii=False) + "\n")
    sys.stdout.flush()
    sys.exit(exit_code)


def is_silent_pcm(path: str) -> bool:
    """Skip digital silence from the recorder without suppressing quiet speech."""
    try:
        with wave.open(path, "rb") as audio:
            if audio.getsampwidth() != 2 or audio.getnframes() == 0:
                return False
            while True:
                block = audio.readframes(32768)
                if not block:
                    return True
                if block.count(b"\x00") != len(block):
                    return False
    except (wave.Error, EOFError):
        return False


def transcribe_with_faster_whisper(audio_path: str, model_name: str, language: str):
    from faster_whisper import WhisperModel

    # CTranslate2 and PyTorch can have different CUDA runtime requirements.
    device = os.getenv("SMARTMEET_WHISPER_DEVICE", "cpu")
    compute_type = "float16" if device == "cuda" else "int8"
    model = WhisperModel(model_name, device=device, compute_type=compute_type,
                         local_files_only=os.path.isdir(model_name))
    segments_iter, info = model.transcribe(audio_path, language=language or None,
                                           beam_size=5, vad_filter=True)
    segments = []
    texts = []
    for seg in segments_iter:
        text = seg.text.strip()
        if text:
            texts.append(text)
            segments.append({"start": round(seg.start, 2), "end": round(seg.end, 2), "text": text})
    return {
        "ok": True,
        "engine": f"faster-whisper({device})",
        "language": getattr(info, "language", language),
        "text": "\n".join(texts),
        "segments": segments,
    }


def transcribe_with_openai_whisper(audio_path: str, model_name: str, language: str):
    import whisper

    model = whisper.load_model(model_name)
    result = model.transcribe(audio_path, language=language or None)
    segments = []
    for seg in result.get("segments", []):
        text = str(seg.get("text", "")).strip()
        if text:
            segments.append(
                {
                    "start": round(float(seg.get("start", 0.0)), 2),
                    "end": round(float(seg.get("end", 0.0)), 2),
                    "text": text,
                }
            )
    return {
        "ok": True,
        "engine": "openai-whisper",
        "language": result.get("language", language),
        "text": str(result.get("text", "")).strip(),
        "segments": segments,
    }


def main() -> None:
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="SmartMeet Local Whisper Transcriber")
    parser.add_argument("--input", required=True, help="Path to WAV or MP4 media file")
    parser.add_argument("--model", default="base", help="Whisper model size (tiny/base/small)")
    parser.add_argument("--language", default="zh", help="Language code, e.g. zh or en")
    args = parser.parse_args()

    if not os.path.isfile(args.input):
        emit({"ok": False, "error": f"找不到待转录媒体文件: {args.input}"}, exit_code=2)

    if is_silent_pcm(args.input):
        emit({"ok": True, "engine": "SILENT_PCM", "language": args.language,
              "text": "", "segments": []})

    errors = []
    try:
        emit(transcribe_with_faster_whisper(args.input, args.model, args.language))
    except ImportError as exc:
        errors.append(f"faster-whisper 未安装 ({exc})")
    except Exception as exc:
        errors.append(f"faster-whisper 执行失败 ({exc})")

    try:
        emit(transcribe_with_openai_whisper(args.input, args.model, args.language))
    except ImportError as exc:
        errors.append(f"openai-whisper 未安装 ({exc})")
    except Exception as exc:
        errors.append(f"openai-whisper 执行失败 ({exc})")

    emit(
        {
            "ok": False,
            "error": "本地 Whisper 转录不可用: " + "; ".join(errors) + "。请运行 scripts/setup_env.ps1 -InstallMissing 或切换至 OpenAI API 模式。",
        },
        exit_code=1,
    )


if __name__ == "__main__":
    main()
