# Deploying the server

One small Ubuntu 24.04 VM (Oracle Always Free A1.Flex, or Google's free e2-micro) runs everything in Docker:
Caddy for HTTPS, the API, Postgres and Redis. There's no domain to buy: `<ip-with-dashes>.sslip.io` points at the
VM, and Caddy gets a Let's Encrypt certificate for it.

## First deploy

1. The VM allows ports 22, 80 and 443 (cloud firewall), and your SSH key is on it (user `ubuntu`).
2. On the PC, in Git Bash:
   ```
   server/.venv/Scripts/python tools/content/compile.py --release
   deploy/deploy.sh <public-ip> [path-to-ssh-key]
   ```
   The default key is `~/.ssh/oracle-multilingo.key`. The script prints `Live: https://…sslip.io` once `/health`
   answers.
3. Build the app for that server:
   ```
   .\gradlew.bat :app:assembleRelease -PapiBaseUrl=https://<ip-with-dashes>.sslip.io
   ```

## What the scripts do

- `deploy.sh` copies the server code, the content packs and this folder to the VM, then runs `setup-vm.sh` there.
- On the first deploy it writes the VM's `.env`:
  - new random `JWT_SECRET` and `POSTGRES_PASSWORD`;
  - only the AI settings from the PC's `.env`.
- Later deploys keep that `.env`, so accounts and logins survive.
- `setup-vm.sh` installs Docker, adds 2 GB of swap on small VMs and opens 80/443 in Oracle's image firewall. It then
  starts the stack. It is safe to run again.

## Day to day

```
ssh -i ~/.ssh/oracle-multilingo.key ubuntu@<ip>
cd multilingo
sudo docker compose ps                  # what runs
sudo docker compose logs --tail 100 api # server log
sudo docker compose restart api
```

To change an AI key, edit `multilingo/.env` on the VM, then run `sudo docker compose up -d`.

## Backups

Every day at 03:17 the VM saves the database to `multilingo/backups/db-<date>.sql.gz` and keeps the last 14.
These copies stay on the same VM, so copy one to the PC from time to time:
`scp -i ~/.ssh/oracle-multilingo.key ubuntu@<ip>:multilingo/backups/db-*.sql.gz .`

To restore a backup:
```
gunzip -c backups/db-<date>.sql.gz | sudo docker compose exec -T db psql -U multilingo multilingo
```

## Not done yet

- Monitoring.
- Copying backups off the VM automatically.
