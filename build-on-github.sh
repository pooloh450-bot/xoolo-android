#!/data/data/com.termux/files/usr/bin/bash
# Puts this project in YOUR private GitHub repo, lets GitHub build the APK, and downloads it to your phone's Downloads.
# Run inside Termux, from the unzipped project folder:   bash build-on-github.sh
set -e
export NO_COLOR=1 # otherwise gh asks Termux for its colours, and the answers land in your next command as strange text
REPO="${1:-xoolo-android}"

command -v git >/dev/null || pkg install -y git
command -v gh  >/dev/null || pkg install -y gh
[ -d ~/storage/downloads ] || termux-setup-storage

# 1) Sign in to GitHub once (it shows a code; open the link in your browser and type the code)
gh auth status >/dev/null 2>&1 || gh auth login --hostname github.com --git-protocol https --web

# 2) Never upload private files (gitignore already blocks them; this double-checks)
rm -f app/google-services.json
if grep -rIl --exclude-dir=.git -E "BEGIN (RSA )?PRIVATE KEY|\"private_key\"" . >/dev/null 2>&1; then echo "Stopped: a private key file is in this folder. Remove it first."; exit 1; fi

# 3) Create the private repo the first time, then push
git config --global user.name  >/dev/null || git config --global user.name  "$(gh api user -q .login)"
git config --global user.email >/dev/null || git config --global user.email "$(gh api user -q .id)+$(gh api user -q .login)@users.noreply.github.com"
[ -d .git ] || { git init -q -b main; }
git add -A
git commit -qm "Android app update $(date +%Y-%m-%d_%H%M)" || true
if ! git remote get-url origin >/dev/null 2>&1; then
  if gh repo view "$REPO" >/dev/null 2>&1; then git remote add origin "https://github.com/$(gh api user -q .login)/$REPO.git"
  else gh repo create "$REPO" --private --source=. --remote=origin; fi
fi
# a fresh unzip of a newer version has no history: the zip is the newest code, so it replaces what's on GitHub
git push -u origin main 2>/dev/null || git push -u --force origin main

# 4) Wait for the cloud build, then download the APK
echo "Waiting for GitHub to build the app (about 5–10 minutes)…"
SHA=$(git rev-parse HEAD); NWO=$(gh repo view --json nameWithOwner -q .nameWithOwner); RUN=""
for i in $(seq 1 30); do sleep 5; RUN=$(gh run list --repo "$NWO" --workflow android.yml --commit "$SHA" --limit 1 --json databaseId -q '.[0].databaseId'); [ -n "$RUN" ] && break; done
[ -n "$RUN" ] || { echo "GitHub didn't start a build. Open your repo → Actions on github.com."; exit 1; }
gh run watch "$RUN" --exit-status || {
  LOG=~/storage/downloads/build-log.txt; gh run view "$RUN" --log-failed > "$LOG" || true
  clear; echo "The build failed. Send Claude a screenshot of this:"; echo
  if grep -q " e: " "$LOG"; then grep " e: " "$LOG" | sed 's/.* e: //; s#.*/arcade/##' | cut -c1-230 | head -25
  else grep -A12 -E "What went wrong|rror:" "$LOG" | cut -f3- | cut -c30-250 | head -30; fi
  exit 1; }
rm -rf ~/storage/downloads/OurLittleWorld-apk
gh run download "$RUN" -n OurLittleWorld-debug-apk -D ~/storage/downloads/OurLittleWorld-apk
echo
echo "Done. Open My Files → Downloads → OurLittleWorld-apk: OurLittleWorld-debug.apk"
