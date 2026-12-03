#!/bin/sh
# SHOTS=папка для снимков экранов, ICONS=папка с картинками <id>.img (необязательно)
cd "$(dirname "$0")" && gradle testDebugUnitTest --rerun-tasks -q --console=plain "$@"
