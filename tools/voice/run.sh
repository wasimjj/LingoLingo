#!/bin/sh
# Candidates with two engines, choice, test lines, measurements. About an hour on an 8 GB GPU.
cd "$(dirname "$0")/../.." || exit 1
export HF_HOME="$PWD/.tools/voice/hf" PYTHONIOENCODING=utf-8 HF_HUB_OFFLINE=1
P=.tools/voice/.venv/Scripts/python
for e in qwen voxcpm; do $P tools/voice/bench.py design $e; done
$P -u tools/voice/judge.py choose
$P tools/voice/cast.py
for e in qwen voxcpm; do $P tools/voice/bench.py lines $e; done
$P -u tools/voice/judge.py
