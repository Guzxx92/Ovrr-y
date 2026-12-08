#!/bin/bash
set -e

REPO_URL="https://github.com/Guzxx92/Ovrr-y.git"

VERSION=${1:-}
MSG=${2:-${VERSION:+Release $VERSION}}
MSG=${MSG:-Update}

for cmd in git curl python; do
  command -v "$cmd" >/dev/null 2>&1 || {
    echo "[!] $cmd is required"
    exit 1
  }
done

if [ ! -d ".git" ]; then
  git init -q -b main
fi

read -rsp "GitHub Token: " GITHUB_TOKEN
echo

[ -n "$GITHUB_TOKEN" ] || {
  echo "[!] Token cannot be empty"
  exit 1
}

export GITHUB_TOKEN
export GIT_TERMINAL_PROMPT=0

ASKPASS=$(mktemp)
trap 'rm -f "$ASKPASS"' EXIT

cat > "$ASKPASS" <<'EOF'
#!/bin/sh
case "$1" in
  *Username*) echo "x-access-token" ;;
  *Password*) echo "$GITHUB_TOKEN" ;;
esac
EOF

chmod 700 "$ASKPASS"
export GIT_ASKPASS="$ASKPASS"

echo "[+] Getting GitHub account"

USER_DATA=$(curl -fsSL \
  -H "Authorization: Bearer $GITHUB_TOKEN" \
  -H "Accept: application/vnd.github+json" \
  https://api.github.com/user) || {
    echo "[!] Failed to get GitHub account"
    exit 1
  }

GIT_NAME=$(printf '%s' "$USER_DATA" | python -c 'import sys,json; d=json.load(sys.stdin); print(d.get("name") or d["login"])')

GIT_EMAIL=$(printf '%s' "$USER_DATA" | python -c 'import sys,json; d=json.load(sys.stdin); print(d.get("email") or str(d["id"])+"+"+d["login"]+"@users.noreply.github.com")')

git config user.name "$GIT_NAME"
git config user.email "$GIT_EMAIL"

echo "[+] Git identity: $GIT_NAME <$GIT_EMAIL>"

echo "AUTO PUSH PROJECT (GITHUB)"
echo "Repo    : $REPO_URL"
echo "Version : ${VERSION:-None}"
echo "-------------------------"

if ! git remote get-url origin >/dev/null 2>&1; then
  git remote add origin "$REPO_URL"
else
  git remote set-url origin "$REPO_URL"
fi

echo "[+] Detecting branch"

REMOTE_BRANCH=$(git ls-remote --symref origin HEAD 2>/dev/null | awk '/^ref:/ {sub("refs/heads/", "", $2); print $2}')

BRANCH=${REMOTE_BRANCH:-$(git branch --show-current)}
BRANCH=${BRANCH:-main}

git branch -M "$BRANCH"

echo "Branch  : $BRANCH"
echo "[+] Fetching repository"

if git ls-remote --heads origin "$BRANCH" | grep -q .; then
  git fetch origin "$BRANCH"
  REMOTE_EXISTS=1
else
  REMOTE_EXISTS=0
fi

if [ -n "$VERSION" ]; then
  git tag -d "$VERSION" 2>/dev/null || true

  if git ls-remote --tags origin "refs/tags/$VERSION" | grep -q .; then
    echo "[+] Removing old remote tag"
    git push origin ":refs/tags/$VERSION"
  fi

  if command -v gh >/dev/null 2>&1; then
    if GH_TOKEN="$GITHUB_TOKEN" gh release view "$VERSION" >/dev/null 2>&1; then
      echo "[+] Removing old release"
      GH_TOKEN="$GITHUB_TOKEN" gh release delete "$VERSION" -y
    fi
  fi
fi

echo "[+] Adding project files"

git add .

if ! git diff --cached --quiet; then
  git commit -m "$MSG"
fi

if ! git rev-parse --verify HEAD >/dev/null 2>&1; then
  echo "[!] No files to commit"
  exit 1
fi

if [ "$REMOTE_EXISTS" = 1 ]; then
  echo "[+] Syncing with GitHub"

  if git merge-base HEAD "origin/$BRANCH" >/dev/null 2>&1; then
    git pull --rebase origin "$BRANCH"
  else
    git merge "origin/$BRANCH" --allow-unrelated-histories --no-edit
  fi
fi

echo "[+] Pushing project"

git push -u origin "$BRANCH"

if [ -n "$VERSION" ]; then
  echo "[+] Creating tag"

  git tag -a "$VERSION" -m "$MSG"
  git push origin "$VERSION"

  if command -v gh >/dev/null 2>&1; then
    GH_TOKEN="$GITHUB_TOKEN" gh release create "$VERSION" \
      --title "$MSG" \
      --notes "Release $VERSION"

    echo "[✓] GitHub Release created"
  fi
fi

echo "-------------------------"
echo "[✓] Deployment complete"