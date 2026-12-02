#!/usr/bin/env sh
# Small Gradle bootstrapper for OGX Mobile. Downloads the pinned Gradle version once.
set -eu

GRADLE_VERSION="9.6"
GRADLE_HOME_BASE="${GRADLE_USER_HOME:-$HOME/.gradle}/ogx-bootstrap"
GRADLE_DIR="$GRADLE_HOME_BASE/gradle-$GRADLE_VERSION"
GRADLE_BIN="$GRADLE_DIR/bin/gradle"

if [ ! -x "$GRADLE_BIN" ]; then
    mkdir -p "$GRADLE_HOME_BASE"
    ARCHIVE="$GRADLE_HOME_BASE/gradle-$GRADLE_VERSION-bin.zip"
    URL="https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
    echo "Downloading Gradle $GRADLE_VERSION..."
    if command -v curl >/dev/null 2>&1; then
        curl -fL "$URL" -o "$ARCHIVE"
    elif command -v wget >/dev/null 2>&1; then
        wget -O "$ARCHIVE" "$URL"
    else
        echo "curl or wget is required to download Gradle." >&2
        exit 1
    fi
    if ! command -v unzip >/dev/null 2>&1; then
        echo "unzip is required. On Termux run: pkg install unzip" >&2
        exit 1
    fi
    unzip -q -o "$ARCHIVE" -d "$GRADLE_HOME_BASE"
    rm -f "$ARCHIVE"
fi

exec "$GRADLE_BIN" "$@"
