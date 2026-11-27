#!/usr/bin/env bash
# strip_xml_ws.sh
# Usage:
#   ./strip_xml_ws.sh safe  input.xml   -> in-place conservative cleanup (streaming)
#   ./strip_xml_ws.sh minify input.xml  -> in-place aggressive minify (may slurp file)
#
# Always creates a .bak copy before modifying.

set -euo pipefail

mode="${1:-safe}"
infile="${2:-}"

if [[ -z "$infile" ]]; then
  echo "Usage: $0 {safe|minify} path/to/input.xml"
  exit 2
fi

if [[ ! -f "$infile" ]]; then
  echo "Error: file not found: $infile"
  exit 3
fi

bak="${infile}.bak.$(date +%Y%m%d%H%M%S)"
echo "Backing up original to: $bak"
cp -- "$infile" "$bak"

case "$mode" in
  safe)
    # Streaming-safe:
    #  - trim leading/trailing whitespace per line
    #  - collapse runs of blank lines into single blank line
    #  - collapse runs of >1 spaces into a single space (within lines)
    # This does NOT remove whitespace between tags spanning lines (conservative).
    awk '
      { gsub(/^[[:space:]]+/, ""); gsub(/[[:space:]]+$/, ""); }
      NF==0 { if (blank==0) { print ""; blank=1 } next }
      { blank=0; gsub(/[[:space:]]{2,}/," "); print }
    ' "$bak" > "${infile}.tmp" && mv "${infile}.tmp" "$infile"
    echo "Safe cleanup complete: $infile"
    ;;

  minify)
    # Aggressive minify:
    #  - remove whitespace between tags: >   \n   <  =>  ><
    #  - trim leading/trailing whitespace on whole document
    # Note: We use Perl's slurp mode (reads entire file into memory).
    #       For very large files (hundreds of MB) ensure you have enough RAM.
    if ! command -v perl >/dev/null 2>&1; then
      echo "Error: perl required for minify mode. Install perl or use 'safe' mode."
      exit 4
    fi

    perl -0777 -pe '
      # Remove XML comments? (keep commented out by default)
      # s/<!--.*?-->//gs;

      # Collapse whitespace between tags (this preserves text nodes)
      s/>\s+</></gs;

      # Optional: collapse multiple internal spaces (inside text nodes)
      # Uncomment the next line if you want to also replace runs of spaces inside text nodes with a single space:
      # s/([^\t\n\r ]) {2,}/$1 /g;

      # Trim leading/trailing whitespace of the whole file
      s/^\s+//;
      s/\s+$//;
    ' "$bak" > "${infile}.tmp" && mv "${infile}.tmp" "$infile"

    echo "Minify complete: $infile"
    ;;

  *)
    echo "Unknown mode: $mode"
    echo "Usage: $0 {safe|minify} path/to/input.xml"
    exit 2
    ;;
esac

# Show size change (helpful)
orig_size=$(stat -c%s "$bak" 2>/dev/null || stat -f%z "$bak")
new_size=$(stat -c%s "$infile" 2>/dev/null || stat -f%z "$infile")
printf "Original: %s bytes\nNew: %s bytes\n" "$orig_size" "$new_size"
