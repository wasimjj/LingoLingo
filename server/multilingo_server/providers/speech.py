"""Interfaces for speech services. Implementations land in later milestones:

- SttProvider: faster-whisper (server) in M3/M4; on-device Android SpeechRecognizer is client-side.
- TtsProvider: Piper pre-rendering in M2; optional premium adapter later.
- PronunciationScorer: wav2vec2 phoneme CTC + alignment in M5.

Keeping them here now fixes the seams so features never import a concrete engine.
"""
from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass, field


@dataclass(frozen=True)
class AudioClip:
    pcm16: bytes
    sample_rate: int = 16_000


@dataclass
class Transcript:
    text: str
    language: str
    confidence: float | None = None


@dataclass
class PhonemeScore:
    ipa: str
    score: int
    verdict: str  # good | close | improve | missing
    heard: str | None = None
    tip_id: str | None = None


@dataclass
class PronunciationReport:
    overall: int
    phonemes: list[PhonemeScore] = field(default_factory=list)
    stress_ok: bool | None = None
    rhythm: float | None = None
    intonation: float | None = None
    rate_syllables_per_sec: float | None = None


class SttProvider(ABC):
    @abstractmethod
    async def transcribe(self, audio: AudioClip, language: str, hint: str | None = None) -> Transcript: ...


class TtsProvider(ABC):
    @abstractmethod
    async def synthesize(self, text: str, voice: str, rate: float = 1.0) -> bytes: ...


class PronunciationScorer(ABC):
    @abstractmethod
    async def score(self, audio: AudioClip, expected_ipa: list[str], language: str) -> PronunciationReport: ...
