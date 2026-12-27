#!/usr/bin/env bash
# From the PC (Git Bash): copies the server, the content packs and this folder to the VM and starts everything.
#   deploy/deploy.sh <public-ip> [ssh-key]        e.g. deploy/deploy.sh 141.145.204.199
# The first run writes the VM's .env: AI keys from the repo .env, new random JWT and database secrets.
# Later runs keep the VM's .env, so accounts and logins survive a redeploy.
set -euo pipefail
IP=${1:?usage: deploy.sh <public-ip> [ssh-key]}
KEY=${2:-$HOME/.ssh/oracle-multilingo.key}
DOMAIN="${IP//./-}.sslip.io"
SSH="ssh -i $KEY -o StrictHostKeyChecking=accept-new ubuntu@$IP"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

[ -f content-packs/build/index.json ] || { echo "Content packs missing: run tools/content/compile.py --release first"; exit 1; }

STAGE=$(mktemp -d)
mkdir -p "$STAGE/multilingo/server" "$STAGE/multilingo/content-packs"
cp -r deploy/docker-compose.yml deploy/Caddyfile deploy/setup-vm.sh deploy/site "$STAGE/multilingo/"
cp -r server/Dockerfile server/pyproject.toml server/alembic server/alembic.ini server/multilingo_server "$STAGE/multilingo/server/"
find "$STAGE" -name __pycache__ -prune -exec rm -rf {} +
cp content-packs/build/*.json "$STAGE/multilingo/content-packs/"

if ! $SSH test -f multilingo/.env; then
  rand() { python -c "import secrets; print(secrets.token_urlsafe(48))"; }
  {
    echo "DOMAIN=$DOMAIN"
    echo "JWT_SECRET=$(rand)"
    echo "POSTGRES_PASSWORD=$(rand)"
    echo "CORS_ORIGINS="
    # Only the AI settings and the public Google client ID travel; nothing else from the PC's .env.
    grep -E '^(GOOGLE_CLIENT_ID|OPENAI_BASE_URL|OPENAI_API_KEY|OPENAI_MODELS|GEMINI_API_KEY|GEMINI_MODELS|OPENROUTER_API_KEY|OPENROUTER_MODELS|CEREBRAS_API_KEY|CHATGPT_API_KEY|CHATGPT_MODELS|AI_DAILY_TOKEN_BUDGET)=' .env || true
  } > "$STAGE/multilingo/.env"
fi

tar -C "$STAGE" -czf "$STAGE/m.tgz" multilingo
scp -i "$KEY" -q "$STAGE/m.tgz" "ubuntu@$IP:m.tgz"
rm -rf "$STAGE"
$SSH 'tar -xzf m.tgz && rm m.tgz && bash multilingo/setup-vm.sh'

echo "Waiting for https://$DOMAIN/health ..."
for _ in $(seq 1 40); do
  if curl -fsS "https://$DOMAIN/health"; then echo; echo "Live: https://$DOMAIN"; exit 0; fi
  sleep 15
done
echo "Not answering yet. Check: $SSH 'cd multilingo && sudo docker compose logs --tail 50'"
exit 1
