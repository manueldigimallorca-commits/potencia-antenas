#!/usr/bin/env bash
# Genera un keystore de release y los secretos para GitHub Actions.
# Uso: ./scripts/create-keystore.sh [alias] [ruta_salida]

set -euo pipefail

ALIAS="${1:-potencia-antenas}"
OUTPUT="${2:-./keystore/release.keystore}"
DNAME="CN=Potencia Antenas, OU=Personal, O=Personal, L=Eivissa, ST=Illes Balears, C=ES"

if ! command -v keytool >/dev/null 2>&1; then
  if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/keytool" ]; then
    KEYTOOL="$JAVA_HOME/bin/keytool"
  else
    echo "No se encuentra keytool. Instala un JDK (17+) o define JAVA_HOME." >&2
    exit 1
  fi
else
  KEYTOOL="keytool"
fi

if [ -e "$OUTPUT" ]; then
  echo "Ya existe $OUTPUT. No lo sobrescribo." >&2
  exit 1
fi

mkdir -p "$(dirname "$OUTPUT")"

PASSWORD="$(LC_ALL=C tr -dc 'A-HJ-NP-Za-km-z2-9' < /dev/urandom | head -c 28)"

"$KEYTOOL" -genkeypair -v \
  -keystore "$OUTPUT" \
  -alias "$ALIAS" \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -storepass "$PASSWORD" \
  -keypass "$PASSWORD" \
  -dname "$DNAME"

DIR="$(cd "$(dirname "$OUTPUT")" && pwd)"
BASE64_FILE="$DIR/KEYSTORE_BASE64.txt"
SECRETS_FILE="$DIR/SECRETOS.txt"

base64 < "$OUTPUT" | tr -d '\n' > "$BASE64_FILE"

cat > "$SECRETS_FILE" <<EOF
Potencia Antenas - secretos de firma
Generado: $(date '+%Y-%m-%d %H:%M:%S')

Guarda este archivo en un lugar seguro y NO lo subas al repositorio.

KEYSTORE_BASE64      (contenido de KEYSTORE_BASE64.txt)
KEYSTORE_PASSWORD    $PASSWORD
KEY_ALIAS            $ALIAS
KEY_PASSWORD         $PASSWORD

Keystore: $(cd "$DIR" && pwd)/$(basename "$OUTPUT")
EOF

echo ""
echo "Keystore creado: $OUTPUT"
echo "Secretos:        $SECRETS_FILE"
echo ""
echo "Copia la carpeta keystore/ a un lugar seguro. Si pierdes el keystore no podrás actualizar la app."
