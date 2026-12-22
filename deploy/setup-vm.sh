#!/usr/bin/env bash
# Runs ON the VM (Ubuntu 24.04, Oracle or Google), from the folder deploy.sh copied over. Safe to run again.
set -euo pipefail
cd "$(dirname "$0")"

if ! command -v docker >/dev/null; then
  sudo apt-get update -qq
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq docker.io docker-compose-v2
  sudo usermod -aG docker "$USER"
fi

# Small VMs (Google's e2-micro has 1 GB): add swap so the image build and Postgres fit.
if [ "$(awk '/MemTotal/ {print $2}' /proc/meminfo)" -lt 4000000 ] && ! swapon --show | grep -q /swapfile; then
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile >/dev/null && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

# Oracle's Ubuntu image rejects everything but SSH in its own firewall, on top of the cloud's security list.
if sudo iptables -C INPUT -j REJECT --reject-with icmp-host-prohibited 2>/dev/null; then
  for p in 443 80; do
    sudo iptables -C INPUT -p tcp --dport $p -j ACCEPT 2>/dev/null || sudo iptables -I INPUT 5 -p tcp --dport $p -j ACCEPT
  done
  command -v netfilter-persistent >/dev/null && sudo netfilter-persistent save >/dev/null
fi

chmod 600 .env
sudo docker compose up -d --build
sudo docker image prune -f >/dev/null
sudo docker compose ps
