# Public demo

How to run the public demo at https://steril.89.167.113.165.sslip.io on a server that
already hosts another project.

```
internet -> Caddy of the other project (80, 443)
              -> steril-web (nginx: frontend, /api)  -> backend -> PostgreSQL
                 network steril-edge                    network internal
```

- No container of this project opens a port on the server. Only the web container is in
  the network that Caddy joins.
- GitHub Actions builds the images after the tests pass on `main`. The server only
  downloads them.
- The login page shows the demo password on purpose. The database password exists only in
  `.env` on the server. API keys of washers are random, stored as a hash and shown once.
- Memory limits: PostgreSQL 192 MB, backend 512 MB, web 48 MB, together 752 MB. Measured
  on an x86_64 machine: at most 377 MB in total, during the end-to-end test, 4000 requests
  and a reset.

Commands marked **computer** run on your own computer in the root of this repository. All
others run on the server as a user who may use Docker.

## 1. Check the server

```sh
free -m            # "available" should be above 1000
df -h /            # at least 5 GB free
swapon --show      # no output means no swap
docker ps          # the other project should be healthy before you start
```

## 2. Add 2 GB of swap

Skip this if `swapon --show` printed something. Swap is a safety net for short peaks, so
that Linux does not stop a container of either project.

```sh
cp -p /etc/fstab ~/fstab.before-steril
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
free -m            # the swap line now shows 2047
```

To undo it: `sudo swapoff /swapfile`, remove the line from `/etc/fstab`, then
`sudo rm /swapfile`.

## 3. Copy the files

```sh
sudo mkdir -p /opt/steril-demo && sudo chown "$USER" /opt/steril-demo
```

**computer**

```sh
scp deploy/compose.yml deploy/reset-demo.sh deploy/.env.example root@89.167.113.165:/opt/steril-demo/
git fetch && git rev-parse origin/main      # the value for IMAGE_TAG
```

Check on GitHub that the CI run of this commit is green, including `publish-images`.

```sh
cd /opt/steril-demo
(umask 077 && cp .env.example .env && openssl rand -hex 24)
nano .env          # fill in IMAGE_TAG and the password that was just printed
ls -l .env         # must start with -rw-------
```

PostgreSQL reads the password only when its volume is created. Changing it later in `.env`
alone locks the backend out.

## 4. Check that the images are public

Both packages are public on GitHub, so the server needs no login and no token. A new
package starts as private. If the download in step 5 is denied, open the package on GitHub
and change its visibility there.

## 5. First start

```sh
docker network create steril-edge
cd /opt/steril-demo
docker compose config -q                    # no output means the file is valid
docker compose pull
docker compose up -d --wait
docker compose ps                           # three services, all healthy
```

The demo runs now but is not reachable from the internet yet. Test it from inside:

```sh
docker compose exec web wget -qO- http://127.0.0.1:8080/ | head -5
```

## 6. Connect the existing Caddy

### The change in the other project

Make it in the repository of the other project, with its own pull request. That repository
has no CI, so check the change on your own computer before you merge it:

```sh
docker run --rm -e PUBLIC_HOSTNAME=89.167.113.165.sslip.io \
  -v "$PWD/deploy/vps/Caddyfile:/etc/caddy/Caddyfile:ro" caddy:2-alpine \
  caddy validate --config /etc/caddy/Caddyfile      # "Valid configuration"
POSTGRES_PASSWORD=x PUBLIC_HOSTNAME=x docker compose \
  -f docker-compose.yml -f docker-compose.prod.yml config -q      # no output
```

`deploy/vps/Caddyfile`, add at the end:

```
steril.89.167.113.165.sslip.io {
	reverse_proxy steril-web:8080
}
```

`docker-compose.prod.yml`, add `networks` to the service `caddy`:

```yaml
  caddy:
    # ... keep everything that is there
    networks:
      - default
      - steril-edge
```

and at the end of the file:

```yaml
networks:
  steril-edge:
    external: true
```

`default` has to be in the list. Without it, Caddy loses its own backend and frontend.
From now on the network `steril-edge` must exist, or the other project does not start.

### Apply it without stopping Caddy

`docker compose up` would replace the Caddy container, and the other site would be offline
for a moment. The steps below change the running container instead. The compose change
makes sure that the next normal update of the other project keeps the connection.

Keep the same terminal open for all of this, because it uses the variable `CADDY`.

```sh
cd ~/monitoring-failure-prediction          # the folder of the other project
cp deploy/vps/Caddyfile ~/Caddyfile.before-steril
cp docker-compose.prod.yml ~/docker-compose.prod.yml.before-steril
CADDY=$(docker ps -q --filter label=com.docker.compose.project=monitoring-failure-prediction \
  --filter label=com.docker.compose.service=caddy)
echo "$CADDY"                               # must print exactly one id
```

The folder on the server is not a git checkout, so `git pull` does not work there. Copy only
the two changed files. Do not run the `up` command of that project.

**computer**, in the repository of the other project, after the merge:

```sh
git switch main && git pull --ff-only
scp deploy/vps/Caddyfile root@89.167.113.165:monitoring-failure-prediction/deploy/vps/
scp docker-compose.prod.yml root@89.167.113.165:monitoring-failure-prediction/
```

Then check both files on the server:

```sh
docker run --rm -e PUBLIC_HOSTNAME=89.167.113.165.sslip.io \
  -v "$PWD/deploy/vps/Caddyfile:/etc/caddy/Caddyfile:ro" caddy:2-alpine \
  caddy validate --config /etc/caddy/Caddyfile      # "Valid configuration"
docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod config -q
```

Stop here if one of them reports an error, and copy the two backups back. Caddy itself has
not changed yet. Otherwise:

```sh
docker network connect steril-edge "$CADDY"
docker exec -i "$CADDY" caddy reload --adapter caddyfile --config - < deploy/vps/Caddyfile
docker logs --since 2m "$CADDY" 2>&1 | grep -i steril     # the certificate takes up to a minute
```

The file is sent through standard input on purpose. Some tools replace a file instead of
writing into it, and then the running container still sees the old one. If Caddy refuses a
config, it keeps using the old one.

### Undo it

```sh
cd ~/monitoring-failure-prediction
docker exec -i "$CADDY" caddy reload --adapter caddyfile --config - < ~/Caddyfile.before-steril
docker network disconnect steril-edge "$CADDY"
cp ~/Caddyfile.before-steril deploy/vps/Caddyfile
cp ~/docker-compose.prod.yml.before-steril docker-compose.prod.yml
```

If the terminal was closed, set `CADDY` again first. If the two files were changed after
the backup, do not copy the backups back. Remove only the lines of this step instead, and
reload Caddy with the edited file. Then revert the pull request in the
other repository.

## 7. Verify

```sh
URL=https://steril.89.167.113.165.sslip.io
curl -s -o /dev/null -w '%{http_code}\n' $URL/                  # 200
curl -s -o /dev/null -w '%{http_code}\n' $URL/api/auth/me       # 401, so the backend answers
curl -sI http://steril.89.167.113.165.sslip.io/ | head -3       # a redirect to https
curl -si $URL/api/auth/me | grep -i set-cookie                  # Secure; SameSite=Lax
curl -s $URL/actuator/health | head -1                          # <!doctype html>, not the health data
curl -s -o /dev/null -w '%{http_code}\n' https://89.167.113.165.sslip.io/health   # the other project: 200
docker stats --no-stream
free -m
```

Log in with both accounts in a browser, and open the other site once.

## 8. Reset the data every night

Try the script by hand first. It takes about 30 seconds, and the demo is offline
during that time.

```sh
/opt/steril-demo/reset-demo.sh
```

Then add it with `crontab -e`, as the user who runs Docker:

```
30 8 * * * /opt/steril-demo/reset-demo.sh > /opt/steril-demo/reset.log 2>&1
```

Cron uses the time zone of the server, which is UTC. 08:30 UTC is 03:30 in Montreal in
winter and 04:30 in summer. The log contains only the last run.

The script stops the backend, drops and creates the database `tracker` inside the
PostgreSQL container of the compose project `steril-demo`, and starts the backend, which
creates the tables and the demo data again. This also logs everyone out. The project name
is fixed in the script, so it cannot reach the database of another project.

## Update

**computer:** `git fetch && git rev-parse origin/main`. If `deploy/` changed, copy
`compose.yml` and `reset-demo.sh` again as in step 3.

```sh
cd /opt/steril-demo
sed -n 's/^IMAGE_TAG=//p' .env > previous-image-tag      # for a rollback
nano .env                                   # set the new IMAGE_TAG
docker compose pull && docker compose up -d --wait
```

The demo is offline while the backend starts. Later, remove old images one by one with
`docker image rm`. Do not use `docker system prune`, because it also affects the other
project.

## Roll back

Put the value from `previous-image-tag` back into `.env` as `IMAGE_TAG` and run
`docker compose pull && docker compose up -d --wait`. If the backend does not become
healthy, the newer version has changed the tables. Then run `./reset-demo.sh`, which
creates them again for the old version.

## Look for a problem

```sh
cd /opt/steril-demo
docker compose ps
docker compose logs --tail 100 backend
docker inspect steril-demo-backend-1 --format '{{.RestartCount}} {{.State.OOMKilled}}'
```

The logs contain the IP addresses of visitors. Each container keeps at most 30 MB.

## System updates and a reboot

Plan them, because both sites go offline. Not only a reboot does this: an update of Docker
itself also stops all containers.

**What comes back.** All long-running containers of both projects have the restart policy
`unless-stopped`, so they start again by themselves. A container that was stopped by hand
before the reboot stays stopped. The one-time jobs `migrate` and `producer` of the other
project do not run again.

This was tried with a real reboot on 31 December 2026. Nothing had to be started by hand.
The other site was offline for about 30 seconds and the demo for about 50.

Before:

```sh
docker ps --format '{{.Names}} {{.Status}}'      # everything healthy, note what runs
docker inspect $(docker ps -q) --format '{{.Name}} {{.HostConfig.RestartPolicy.Name}}'   # all unless-stopped
cat /var/run/reboot-required.pkgs                # why a reboot is needed, if it is
sudo apt update && apt list --upgradable         # look for docker and containerd
```

Update and reboot:

```sh
sudo apt upgrade
sudo reboot
```

`apt` may keep back some packages, such as `docker-ce`, because they need more than a normal
upgrade. Do not force them together with other updates.

After, connect again and wait about two minutes. Then check:

```sh
swapon --show                                    # /swapfile is active again
docker ps --format '{{.Names}} {{.Status}}'      # six of the other project, three steril-demo
docker network inspect steril-edge --format '{{range .Containers}}{{.Name}} {{end}}'   # Caddy and web
curl -s -o /dev/null -w '%{http_code}\n' https://89.167.113.165.sslip.io/health
curl -s -o /dev/null -w '%{http_code}\n' https://89.167.113.165.sslip.io/api/series
```

Both must print 200. Run step 7 for this project, and open both sites in a browser. The
demo data survives a reboot, but everyone is logged out.

If a container of the other project is missing, start it by name, the data stores first.
Do not use `docker compose start` or `up` for this. They could also run its `producer`
again, which must not happen without the preparation that project describes.

```sh
P=monitoring-failure-prediction
docker start $P-timescaledb-1 $P-redpanda-1
docker ps --format '{{.Names}} {{.Status}}'      # repeat until both are healthy
docker start $P-backend-1 $P-frontend-1 $P-consumer-1
docker start $P-caddy-1
```

## Remove

Start with Caddy. If the network is removed while the other project still uses it, that
project does not start anymore.

1. Follow "Undo it" in step 6, and check that the other site still works.
2. Remove the line from `crontab -e`.
3. Remove the containers and the data of this project:

```sh
cd /opt/steril-demo
docker compose down --volumes
docker network rm steril-edge
docker image ls 'ghcr.io/chaiwat123431/sterile-processing-tracker-*'   # then docker image rm
cd / && sudo rm -r /opt/steril-demo
```
