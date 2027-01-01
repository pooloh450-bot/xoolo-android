#!/data/data/com.termux/files/usr/bin/bash
# One-time setup for free, private auto-updates. Run in Termux from the project folder:   bash setup-updates.sh
# It makes:
#  1) your PERMANENT signing key (so new versions install over the old app, no more deleting)
#  2) a publish key that lets GitHub put each new build into your website's private storage
# Both stay on this phone (~/.xoolo-key) and in your GitHub secrets. Nothing goes into the code.
set -e
REPO="$(gh api user -q .login)/${1:-xoolo-android}"
command -v openssl >/dev/null || pkg install -y openssl-tool
K=~/.xoolo-key; mkdir -p "$K"; chmod 700 "$K"

# 1) the signing key (made once; never made again, or the app would need reinstalling)
if [ ! -f "$K/xoolo.jks" ]; then
  openssl rand -hex 24 > "$K/password"
  PW=$(cat "$K/password")
  openssl req -x509 -newkey rsa:3072 -nodes -keyout "$K/k.pem" -out "$K/c.pem" -days 12000 -subj "/CN=Xoolo/O=Yaxye" 2>/dev/null
  openssl pkcs12 -export -inkey "$K/k.pem" -in "$K/c.pem" -name xoolo -out "$K/xoolo.jks" -passout pass:"$PW"
  rm -f "$K/k.pem" "$K/c.pem"
  echo "Made your permanent signing key."
else
  echo "Your signing key already exists. Keeping it."
fi
[ -f "$K/publish" ] || openssl rand -hex 32 > "$K/publish"
chmod 600 "$K"/*

# 2) give them to GitHub as secrets (hidden; GitHub never shows them again)
base64 -w0 "$K/xoolo.jks" | gh secret set XOOLO_KEYSTORE_B64 --repo "$REPO"
gh secret set XOOLO_KEYSTORE_PASSWORD --repo "$REPO" --body "$(cat "$K/password")"
gh secret set APP_PUBLISH_KEY --repo "$REPO" --body "$(cat "$K/publish")"
echo "GitHub secrets saved in $REPO."

# 3) a backup copy, in case you ever reinstall Termux (keep it private: Google Drive, Restricted)
cp "$K/xoolo.jks" ~/storage/downloads/xoolo-signing-key-BACKUP.jks 2>/dev/null && cp "$K/password" ~/storage/downloads/xoolo-signing-key-PASSWORD.txt 2>/dev/null || true
echo
echo "Last step, in your WEBSITE folder (where you run vercel deploy):"
echo "   npx vercel env add APP_PUBLISH_KEY production < ~/.xoolo-key/publish"
echo "then deploy the website as usual."
