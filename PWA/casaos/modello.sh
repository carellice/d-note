#!/bin/sh
# Il modello vocale dell'app Android (uno zip) nel formato di vosk-browser (tar.gz).
#   sh modello.sh <zip> <cartella di destinazione>
set -e
work=$(mktemp -d)
unzip -q "$1" -d "$work"
mkdir -p "$2"
name=$(basename "$1" .zip)
tar -czf "$2/$name.tar.gz" -C "$work" "$name"
rm -rf "$work"
