#!/usr/bin/env bash
# Installs the pinned Garden CLI release after verifying its sha256 (same pins as apps/api/Dockerfile).
set -euo pipefail
version="0.14.20"
case "$(uname -m)" in
  x86_64) arch=amd64; sum=83e148491e00cb5ca831caeb401a3d1bc5cb8d66b972150af96a129ab7aac505 ;;
  aarch64|arm64) arch=arm64; sum=7a196797625ecd01b13c790809a8ffd2de7c0b6336bff990b8d85b98d342dbce ;;
  *) echo "unsupported arch $(uname -m)" >&2; exit 1 ;;
esac
tmp="$(mktemp -d)"
curl -fsSL --proto '=https' --tlsv1.2 -o "$tmp/garden.tgz" \
  "https://github.com/garden-io/garden/releases/download/${version}/garden-${version}-linux-${arch}.tar.gz"
echo "${sum}  $tmp/garden.tgz" | sha256sum -c -
mkdir -p "$HOME/.local/garden"
tar -xzf "$tmp/garden.tgz" -C "$HOME/.local/garden" --strip-components=1
echo "$HOME/.local/garden" >> "${GITHUB_PATH:-/dev/null}"
"$HOME/.local/garden/garden" version
