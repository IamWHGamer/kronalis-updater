#!/bin/sh
# Compila o kronalis-updater.jar (precisa de um JDK 21).
set -e
cd "$(dirname "$0")"
rm -rf build && mkdir build
javac --release 21 -encoding utf-8 -d build src/com/kronalis/updater/*.java
cp src/updater.properties build/
cp -r src/fontes build/
cp -r src/icones build/
jar cfm kronalis-updater.jar manifest.txt -C build .
