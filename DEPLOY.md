# Deploying the backend

Notes a deploy can't be done safely without. General rules (destructive migrations, the baseline
dump) are in CLAUDE.md, "Migrations".

## Always take a database dump first

Some migrations can't be undone by deploying the previous build. Restoring means restoring a dump,
so take one before every deploy.

## Settings that belong to one server live in untracked files

A deploy is `git pull` on the VPS. `git pull` refuses to run over a tracked file that was edited
by hand on the server, so anything that is true only for one machine must not be written into a
tracked file such as `docker-compose.yml` - the deploy then fails before it builds anything. Such
settings go in two files git ignores:

- **`.env`** - values: `DATABASE_URL`, secrets, `JAVA_OPTS`, and so on.
- **`docker-compose.override.yml`** (in `.gitignore`) - the shape of the containers. Docker Compose
  reads it automatically next to `docker-compose.yml` and merges it over the tracked file, so
  `docker compose up -d` needs no extra flags.

On the production VPS the one such setting is the network: the backend joins the external Docker
network `sunset-net`, which is how it reaches Postgres. That lives in the override file only
(shape of the file - adapt it to what is on the server):

```yaml
# docker-compose.override.yml - on the VPS only, never committed
services:
  backend:
    networks:
      - default
      - sunset-net

networks:
  sunset-net:
    external: true
```

and `DATABASE_URL` in `.env` uses the database container's name on that network. (If Postgres
runs on the host instead, `DATABASE_URL` uses `host.docker.internal`, which `docker-compose.yml`
already maps; no override is needed.) `docker-compose.yml` no longer carries "uncomment this"
scenarios - never hand-edit it on the server.

If the tracked `docker-compose.yml` is already hand-edited on the server, move that edit into the
override file first, then `git checkout docker-compose.yml`, then pull. Before a deploy, `git status`
on the VPS should list nothing tracked as modified.

**`docker compose config` prints the secrets from `.env`** - database password, JWT secrets,
integration keys - because it expands every variable. Its output must never be pasted into a log, a
chat or an issue. To check that the override is picked up, look at the result on the server
without copying it anywhere, e.g. `docker inspect <backend container> --format '{{json .NetworkSettings.Networks}}'`
after `docker compose up -d`.

## V132: rollback only from a dump once early-departure fees exist

V132 adds `Booking.earlyDepartureFee` and `FolioPayment.shiftId`. It is a pure `ADD COLUMN`, so
deploying the previous build right after it is harmless: the columns sit unused.

**That stops being true once any booking has an early-departure fee** (an early checkout where
staff chose "charge the full booking"). The previous build doesn't know the column, so rolling back
the code alone silently drops the fee from:
- the folio balance: the guest appears to owe less;
- the `PAID` ledger settlement: room revenue is posted short.

Nothing errors, and the numbers are simply wrong. From that point the only safe rollback is
restoring the dump taken before the deploy. Check first:

```sql
SELECT count(*) FROM "Booking" WHERE "earlyDepartureFee" > 0;
```

If the count is 0, a code-only rollback is still safe. If it's above 0, restore the dump.

Deploy sunset-beach together with it: its folio and check-out screens read the fields V132 serves.

## V180/V181: rollback once a payment has been cancelled or refunded

Both migrations only add (two audit actions, three columns on `FolioPayment` with defaults). The previous build sums the
signed rows correctly, but it cannot read the new audit actions, so History fails on a page that holds one. Check before a
code-only rollback: `SELECT count(*) FROM "FolioPayment" WHERE kind <> 'PAYMENT';` - 0 is safe.
Deploy sunset-beach together with it.

## V159-V162: booking tracker (additive - nothing destructive)

V159 adds `CTRIP`, `HOTELBEDS`, `AGENT` to the `BookingChannel` enum, V160 three `AuditAction` values, V161 the tables
`ServiceChargeSettings` (seeded at 10.00), `BookingTrackerMonth`, `BookingTrackerSnapshot` and the columns
`Booking.breakfastGuests`, `breakfastRate`, `bookedAt`; V162 moves existing SiteMinder bookings whose own channel name is
Ctrip / Trip.com or Hotelbeds (and that are still `OTHER`) to the new channel. No row is dropped or rewritten except those
channel values.

**A code-only rollback is not safe once V162 has run**: the previous build cannot read the channel value `CTRIP` or
`HOTELBEDS`, so every booking list and report that touches such a booking fails. Restore the dump taken before the deploy, or
first put the channels back (`UPDATE "Booking" SET "channel" = 'OTHER' WHERE "channel" IN ('CTRIP', 'HOTELBEDS', 'AGENT');` -
the enum values themselves stay) and then roll back. Breakfast and `bookedAt` are plain unused columns for the old build.

The weekly snapshot job (Friday 23:55 Bangkok, and an hourly catch-up) writes its first rows within a few minutes of the first
start after this deploy - for the latest Friday, marked `late`. `app.booking-tracker.snapshot-enabled=false` switches it off.

Deploy sunset-beach together with it: its Reports tab, booking page and settings read what these migrations serve.

## V138: unique room type names

V138 makes a room type's name unique ignoring case and spaces at either end. The migration never
fails on old data: if two types already share a name it creates **no** index and logs one WARNING
per group (`V138: 2 room types are named "deluxe": <id> ("Deluxe"), <id> ("Deluxe ")`), and
`RoomService` still refuses any new duplicate. After deploying, look for the warning in the first
start's log, or ask the database:

```sql
SELECT lower(btrim("name")) AS name, count(*), string_agg("id", ', ') AS ids
FROM "Room" GROUP BY 1 HAVING count(*) > 1;
```

No rows: the index exists, nothing to do. Rows: rename or delete the extra types in the admin (a
type with bookings or units can't be deleted - rename it), then create the index by hand:

```sql
CREATE UNIQUE INDEX "Room_name_normalized_key" ON "Room" (lower(btrim("name")));
```

Rolling back to the previous build is safe: the index is just an index.

## V143: names compared ignoring case, outer and repeated spaces

V143 widens V138: a room type's name and a physical room's label (`RoomUnit.label`) are unique after
lower-casing, trimming and collapsing runs of spaces (also no-break and other Unicode spaces) to one -
"Standard   Room" = "standard room", "Q1" = "q1". Like V138 it never fails on old data: with duplicates it
creates no index and logs one WARNING per group (`V143: 2 rooms are labelled "q1": ...`); the services
still refuse any new duplicate. Check, rename the extras in the admin, then create what was left out:

```sql
SELECT sunset_normalize_name("name") AS name, count(*), string_agg("id", ', ') FROM "Room" GROUP BY 1 HAVING count(*) > 1;
SELECT sunset_normalize_name("label") AS label, count(*), string_agg("id", ', ') FROM "RoomUnit" GROUP BY 1 HAVING count(*) > 1;

DROP INDEX IF EXISTS "Room_name_normalized_key";
CREATE UNIQUE INDEX "Room_name_normalized_key" ON "Room" (sunset_normalize_name("name"));
CREATE UNIQUE INDEX "RoomUnit_label_normalized_key" ON "RoomUnit" (sunset_normalize_name("label"));
```

Rolling back to the previous build is safe: these are only an index and a function.

## Gym equipment (Tuya cloud)

The Gym page (fans on Wi-Fi relays, air conditioners behind IR hubs) talks to the Tuya cloud. It needs three
variables in the backend's `.env` on the VPS - without them the page opens and says the integration is not set up:

| Variable | Where to take it |
|---|---|
| `TUYA_CLIENT_ID` | iot.tuya.com -> Cloud -> Development -> project "sunset" -> Overview -> Authorization Key -> Access ID |
| `TUYA_CLIENT_SECRET` | the same place -> Access Secret |
| `TUYA_API_BASE` | the project's data-centre endpoint, same page (Singapore: `https://openapi-sg.iotbing.com`) |

**Restart the backend after adding or changing them** - they are read at start-up, not per request:
`docker compose up -d backend` (a plain `docker compose restart` does not re-read `.env`). Never paste the values into
a chat, a log or a commit; `docker compose config` prints them, same warning as above.

**The IoT Core trial must be extended by hand.** Tuya's Trial Edition stops working when the subscription lapses and the
page then shows "Tuya integration is unavailable — check the IoT Core subscription". Extend it at iot.tuya.com -> Cloud ->
Project management -> the project -> Extend trial period. The trial also allows about 26 000 API calls a month and stops
until the month ends when they run out; nothing polls, the Gym page reads state only when it is opened or refreshed, and
Settings -> Gym shows this month's call count (Bangkok month).

**Air conditioners need one more API on the project.** Switching a relay works with the base subscription; controlling an
air conditioner and listing an IR hub's remotes call the infrared APIs, which Tuya answers with "This API is not subscribed"
(code 28841101) until that service is added to the project: iot.tuya.com -> Cloud -> Development -> project -> Service API ->
the IR control hub service -> subscribe (authorize the project). The Gym page reports it in plain words.

### Gym reservations and the equipment automation

Guests (checked-in, from their account on the site) and the front desk (`/admin/gym/schedule`) reserve the gym; the
equipment follows the reservation by itself. Nothing to configure beyond the Tuya keys above - the defaults are the
owner's - but know how it behaves when something is wrong.

**What it does.** `GymAutomationService` runs once a minute (`app.gym.automation.interval-ms`, default 60000). For
every unfinished reservation it looks for two moments: *switch-on* `leadMinutes` (default 30) before the start, and
*switch-off* at the end (or right after a cancellation, if the equipment had been switched on). At switch-on every
active device that takes part in bookings (Settings -> Gym -> "Switched by gym reservations", on by default for every
device) goes on: fans via their relay, air conditioners with ONE scene command (power 1, mode 0 = cool, 16 degrees,
wind 3 = strongest; ADMIN can change mode/temperature/fan and the lead time under Settings -> Gym). At switch-off
everything goes off, **except** when another reservation starts within the lead time (back-to-back sessions never
switch the equipment off in between, and the second session sends nothing at all at its own switch-on).

**What it never does.** It never reads a device's state and never polls - it spends Tuya quota (about 26 000 calls a
month on the trial) only at those two moments: roughly (devices x 2) calls per reservation. The manual Gym page keeps
working and the automation does not fight it: a fan someone switches off by hand mid-session stays off until the next
transition.

**Restarts and gaps.** The memory is the database (`GymReservationAction`: one row per reservation, device and phase),
not the process. A restart sends nothing twice. A switch-on that was due while the backend was down is sent when it
comes back *if the session has not ended yet*; if it has ended, nothing is switched on (the reservation shows "missed").
A switch-off is always sent. Rarely, a crash between Tuya accepting a command and the row being saved repeats that one
command - harmless, on/off and the scene are idempotent.

**Failures.** One device failing does not stop the others. A failed command is retried on the next minute's run, up
to 3 attempts in all (`app.gym.automation.max-attempts`, pause `app.gym.automation.retry-pause-seconds`), then the
device is marked failed. Every phase ends with one audit entry written by the system (Audit log -> entity "Gym
reservation", action "Gym automation result") naming what went on and what did not, and the schedule shows it on the
reservation: all fine / partly (with the devices that failed and Tuya's reason) / failed. Where to look when the
equipment did not react: 1. the reservation's panel on `/admin/gym/schedule`; 2. the audit log entry above; 3. the
backend log (`docker compose logs backend | grep -i "gym automation"`), which also says why Tuya refused. An unreachable
Tuya shows as "Tuya is not responding"; an expired trial as "Tuya integration is unavailable" (see above).

**Air conditioners need the IR service.** Exactly as for the manual Air 1 / Air 2 controls: the scene command goes
through the IR APIs, which Tuya answers with "This API is not subscribed" (code 28841101) until **IR Control Hub** is
subscribed in the Tuya project (iot.tuya.com -> Cloud -> Development -> project -> Service API -> IR Control Hub ->
subscribe and authorize the project). Until then the fans still switch and the air conditioners are reported as failed
on every reservation. This has not been verified live yet (the subscription was missing when this was built).

**Migrations V141/V142** only add tables and enum values (no destructive step), and V142 adds `GymDevice.inBookings`
(default true for every existing device). The exclusion constraint `gym_reservation_no_overlap` needs no extension
beyond `btree_gist`, which is already installed for the spa.

Migrations V139 (tables) and V140 (audit values) are additive; there is nothing to restore on rollback.

## Lighting (WLED controllers)

The Lighting page talks to WLED controllers on the hotel LAN over plain HTTP (`/json/info`, `/json/state`, `/presets.json`).
The backend runs on the VPS, so - exactly like the ESC/POS printers and the fingerprint terminal - it reaches them **only
through the wg-hotel WireGuard tunnel**:

1. **The tunnel must route the subnet the controllers are on.** On the VPS the `AllowedIPs` of the hotel peer in the wg-hotel
   config must contain that subnet (for example `192.168.1.0/24`), and the hotel-side router/peer must route it back. If the
   printers already work, their subnet is probably the same one - check that the controllers' addresses are inside it.
2. **Give every controller a fixed address** (a DHCP reservation in the hotel router, or a static IP in WLED's Wi-Fi settings).
   The page stores an address, not a MAC.
3. **Check reachability from the backend container** before adding a controller in Settings -> Lighting:
   ```bash
   docker compose exec backend curl -s -m 3 http://<controller-ip>/json/info
   ```
   It must print a JSON object with `"ver"` and `"leds"`. If `curl` is missing in the image, run it on the VPS host
   instead (`curl -s -m 3 http://<controller-ip>/json/info`) - but a host that can reach it while the container cannot
   points at docker's network/forwarding rules, not at the tunnel. No output or a timeout: look at `wg show` (a recent
   handshake) and at the tunnel's `AllowedIPs`.
4. **Set `LIGHTING_ALLOWED_CIDRS` (required).** Put the hotel LAN the controllers are on into the backend's `.env`, as CIDR
   (comma-separated for several; see `.env.example` for the variable, use your own subnet), then
   `docker compose up -d backend` (a plain restart does not re-read `.env`). **Without it lighting is off**: the Lighting
   pages say "not configured" and the server sends nothing to any controller. That is deliberate - the other containers on
   the compose network (the database, the frontend) are in 172.16/12 as well, so "any private address" would let an admin
   point a controller at the database. Pick a range that does **not** contain docker's networks (`docker network inspect`
   shows them). A malformed value stops the backend from starting, on purpose.
5. Optional timeouts: `LIGHTING_CONNECT_TIMEOUT_MS` (2000), `LIGHTING_REQUEST_TIMEOUT_MS` (2500), `LIGHTING_STATE_CACHE_SECONDS` (10).

The address is checked when it is saved and again on every request, so a controller whose DNS name or address later
points somewhere not allowed simply shows as unreachable. Nothing polls the controllers; one that is switched off at the
wall shows "offline" until someone refreshes the page. WLED has no password on its JSON API - the tunnel is what keeps it
private, so do not forward a controller's port to the internet.

Migrations V146 (table) and V147 (audit values) only add things; rolling back to the previous build is safe.

## Receipt and kitchen printers

Nothing to set. A printer's address has to be on a private network (10/8, 172.16/12, 192.168/16; a name that resolves to
such an address is fine) and not this server's own; it is checked when the address is changed and before every job. A
saved printer that fails the check keeps its row, and its jobs stay in Print queue with the reason. Before updating, look
once at the saved addresses (`SELECT name, host FROM "Printer"`): one with a public address would stop printing.

`PRINTING_ALLOW_LOCAL_ADDRESSES=true` lets 127.0.0.1 and this machine's own addresses through. It is for a local stand
with a fake printer; never set it on the production server.

V187 numbers order lines (additive); rolling back to the previous build is safe.

## Staff notifications (Telegram)

Late / absence / terminal / room-block messages to staff, over a Telegram bot. The server **polls** Telegram
(`getUpdates`) - there is no webhook, nothing public listens, no nginx rule and no firewall change; the VPS only needs
to reach `api.telegram.org` over HTTPS (outbound).

1. **Create the bot** in Telegram with @BotFather (`/newbot`) and copy the token. Treat it like a password: it is in
   every request URL to Telegram, so the backend never logs a URL, a request or an exception message of that client.
2. **Put it in the backend's `.env` on the VPS**: `TELEGRAM_BOT_TOKEN=<token>`, then `docker compose up -d backend`
   (a plain restart does not re-read `.env`). Unset or empty means **Telegram is off**: nothing is polled or sent,
   `GET /notifications/status` says `telegramConfigured:false` and the admin pages show "Telegram is not configured".
   `docker-compose.yml` needs no change (`.env` is already the backend's `env_file`).
3. **Check it came up**: the backend log has no `Telegram ... failed` lines, and Settings -> Notifications no longer shows
   the banner (the bot's name appears within a few seconds - the server asks `getMe` once and keeps the answer).
4. **After the deploy, in the admin** (ADMIN): Settings -> Notifications - choose the people who hear about lateness
   ("late recipients") and the **director recipients** (absences, a silent terminal, blocks nobody on shift can take),
   check the thresholds, quiet hours (22:00-07:00 by default) and the morning reminder time (09:00).
   Then, for each employee (MANAGER+): Link Telegram -> show the QR / send the link -> the employee opens it and presses
   **Start** (the bot answers "Linked: name"). An employee without a link still gets a row in the log, marked
   "No channel". Set an employee's language there too (EN / TH / RU; the settings hold the default).
5. Optional (defaults in brackets): `TELEGRAM_POLL_INTERVAL_MS` [200], `TELEGRAM_LONG_POLL_SECONDS` [25],
   `TELEGRAM_BACKOFF_BASE_SECONDS` [3], `TELEGRAM_BACKOFF_MAX_SECONDS` [60], `SCHEDULING_POOL_SIZE` [8],
   `NOTIFICATIONS_SCAN_INTERVAL_MS` [60000], `NOTIFICATIONS_DELIVERY_INTERVAL_MS` [5000], `NOTIFICATIONS_MAX_ATTEMPTS` [5].

6. **Telegram through the hotel's proxy (optional)** - when the VPS sometimes cannot reach `api.telegram.org` at all. The
   hotel runs `tinyproxy` (only `CONNECT` to `api.telegram.org:443`), reachable over the wg-hotel tunnel. On the VPS put its
   address in the backend's `.env`: `TELEGRAM_PROXY=<host>:<port>` (no `http://`), then `docker compose up -d backend`
   (a plain restart does not re-read `.env`). Only the Telegram client uses it; nothing else in the backend goes through it.
   Empty = straight to Telegram, as before. A malformed value stops the backend from starting (the log says
   "TELEGRAM_PROXY must be host:port ...").
   - **Check it**: the backend log has `Telegram requests go through the proxy <host>:<port>, ...` at startup, and
     `GET /notifications/status` (Settings -> Notifications) says `telegramProxyConfigured:true, telegramRoute:"PROXY"`.
   - **If the proxy or the hotel network is down** the backend does not go quiet: after 3 failed polls in a row
     (`TELEGRAM_ROUTE_FAILURE_THRESHOLD`) it logs one WARN `Telegram via proxy failing, switching to direct`, status shows
     `telegramRoute:"DIRECT"` (with the proxy still configured), and every 5 minutes (`TELEGRAM_ROUTE_RETRY_SECONDS`) it
     looks at the proxy again; when it answers, one INFO `Telegram via proxy answers again, switching back to proxy`.
     Direct is only a fallback: on a day when the VPS cannot reach Telegram *and* the hotel is offline, the bot is silent
     (`failingSince` / `consecutiveFailures` in the status say so).

Things that look wrong but are not:

- **The late grace cannot be saved below the terminal's poll interval** (5 minutes with the default
  `app.attendance.device-poll-interval-ms`): a punch cannot be seen sooner.
- **No late / absence message is sent while an attendance terminal has not answered for the silence threshold (15 minutes
  by default), or when no terminal is active.** The directors get one "terminal not responding" and, later, one "back
  online". That is the guard against telling someone they are late because the terminal was off.
- **Messages raised during quiet hours are written at once (the log shows them as pending) and go out when quiet hours
  end**, each as its own message.
- The Thai texts are a first translation and need a native speaker's review (they live in `NotificationMessages`).
- A person who blocks the bot is unlinked automatically (the log shows "The recipient blocked the bot"); linking again
  is a new code. Deactivating an employee removes their link.
- A message is the text as it was worded when raised; changing an employee's language later does not rewrite old ones.

Migrations V148 (tables, columns, the settings row) and V149 (audit values) only add things; rolling back to the previous
build is safe - the new tables are simply unused. To switch the whole feature off without a rollback, unset
`TELEGRAM_BOT_TOKEN`.

## Telling the directors about the staff manual's "What's new"

The backend reads the list of notes the manual publishes (`updates.json`, written by sunset-manual's `updates.py`) and
sends the director recipients one Telegram message a day at most about a new one. Nothing calls into the backend: it
reads a file on the same VPS, mounted into its container **read only**. Telegram has to be set up as above.

1. **Publish the manual once** from a version that writes the feed (`cd ~/sunset-manual && git pull && ./deploy/publish.sh`),
   then `ls -l /var/www/sunset-manual/updates.json` shows it (readable by everyone: the container runs as its own user).
2. **Mount the folder** in the backend's `docker-compose.override.yml` on the VPS (untracked; add to the existing
   `backend` service, Compose adds it to the volumes of `docker-compose.yml`):

   ```yaml
   services:
     backend:
       volumes:
         - /var/www/sunset-manual:/manual:ro
   ```

   Mount the folder, not the file: publishing replaces the file, and a mounted single file would keep showing the old one.
3. **Tell the backend where it is**, in its `.env`: `MANUAL_UPDATES_FILE=/manual/updates.json`, then
   `docker compose up -d backend` (a plain restart does not re-read `.env`). Unset or empty = **off**: nothing is read or
   sent.
4. **Check it**, a minute after the start: `GET /notifications/status` says `manualFeedConfigured:true` and has a
   `manualFeedReadAt`. `false` = the variable did not reach the container (the settings page then says "The server does
   not read the manual's update list yet"). `true` with **no** `manualFeedReadAt` = the file could not be read (mount or
   path): the log has one WARN `The staff manual's update list ... cannot be read`, and the page does not warn.
5. **In the admin** (ADMIN): Settings -> Notification settings -> Recipients & delivery: the directors are chosen there,
   and "Staff manual updates" is on by default.

Optional: `MANUAL_BASE_URL` [`https://sunsetsamui.com/manual`] (the links in the message),
`MANUAL_POLL_INTERVAL_MS` [600000].

What is sent: only notes dated yesterday (hotel day) or later when the server first sees them, so connecting it does not
send the history - **but a note dated today or yesterday that is already published is sent on the first read**. One
message per note, at most one a day; quiet hours hold it until morning.

Migration V164 (a column, a table, a wider `CHECK` on `Notification.type`) only adds things. After a rollback an old
build cannot show the new type on the log page: `DELETE FROM "Notification" WHERE type = 'MANUAL_UPDATED';`.

## Staff bot and shift requests (Telegram)

The same bot, once it is set up as above, is each linked employee's own window onto their schedule (My shifts, My day, My month, My requests, Settings) and the place where the HR director decides requests to move a shift or take a day off. Nothing to configure on the server beyond the token.

1. **Give the HR function to one person** (ADMIN): Users -> the HR checkbox. A second person is refused ("already assigned to ..."). While nobody holds it, or while the holder is on leave, the **administrators** decide - they must have Telegram linked to be messaged, but any administrator can decide on the Shift requests page.
2. **Link the director's chat** like any employee's (Notification channels). Without a link they still see and decide requests on the Shift requests page.
3. **Settings -> Notification settings, "Staff bot and shift requests"** (ADMIN): every function can be switched off; notice before a shift (24 h), move window (14 days), whether today's shift may be requested (no), whether a reason is required (yes), reminders for waiting requests (12 h), the evening-before reminder (18:00; each employee chooses, default off) and roster-change messages (10 minutes after the last change, 14 days ahead).
4. **Department minimums** (Roster -> Coverage) are what the "below minimum" warning in a request is measured against; they warn, they never block.

Things that look wrong but are not:

- **Pressing an old Approve button is safe**: it answers with the request's current status. A request whose shift was changed meanwhile becomes "Expired" and nothing is applied.
- **A "your schedule changed" message arrives about ten minutes after the manager stopped dragging**, once per person and day, and not at all when the day ended up as it was. Changes made by approving a request are not announced (the employee got the decision).
- **The HR director can read the roster and attendance summary but not change them** unless they are also a manager.
- Messages raised during quiet hours (22:00-07:00) wait for the morning, requests included.

Migration V150 (tables, columns, the settings row) and V151 (audit values) only add things; rolling back to the previous build is safe - the new tables are simply unused, and `HR` in a user's functions is only a label to the old code. The old `CHECK` on `Notification.type` and on `User.jobFunctions` is replaced by a wider one; **an old build cannot read a row holding a new notification type** (nothing reads them but the log page), so after a rollback delete those rows if the log page errors: `DELETE FROM "Notification" WHERE type IN ('SHIFT_REQUEST_NEW','SHIFT_REQUEST_DECIDED','SHIFT_REQUEST_EXPIRED','SHIFT_REQUEST_REMINDER','SHIFT_EVE_REMINDER','ROSTER_CHANGED');`.

## Uploads (room photos, floor plans, maintenance photos, medical certificates)

Everything staff upload - room photos, the property, spa and restaurant plans, maintenance task
photos - is a file under `/app/uploads` in the backend container; the database only keeps the
path. `docker-compose.yml` mounts the named volume `uploads` at `/app/uploads`, which is where
`UPLOADS_ROOT` points by default (the container's working directory is `/app` and the default is
`./uploads`) - so `.env` must **not** set `UPLOADS_ROOT` to anything else, or the files land in the
container's own filesystem and are gone after the next `up -d --build`. A normal deploy
(`docker compose build backend && docker compose up -d backend`) keeps the files.

What loses them (the database then still points at images that 404, and the maps show the
"image not found" notice):

- `docker compose down -v`, `docker volume prune` or `docker system prune --volumes` - never run these on the VPS;
- the checkout directory being renamed or cloned again: the volume is named after the compose
  project (`sunset_uploads` for `~/sunset/sunset`), a new project name starts an empty one;
- running the backend outside Docker from another directory: `UPLOADS_ROOT` defaults to `./uploads`,
  relative to wherever it was started. On start the backend logs the absolute path it uses and how
  many files it found (`Uploads root ... holds N file(s)`, or a WARN when it is missing or empty).

Check it on the VPS after a deploy:

```bash
grep UPLOADS_ROOT .env                                # prints nothing (or /app/uploads) - never another path
docker volume ls | grep uploads                      # the volume exists
docker compose exec backend ls /app/uploads          # property-map, spa-map, restaurant-map, rooms, maintenance-tasks
docker compose logs backend | grep "Uploads root"    # the line above, from the last start
```

The Postgres backup (`backup/pg_backup.sh`) does **not** include these files. They have their own
daily backup, installed next to it - see below.

**Medical certificates** (`/app/uploads/medical-certificates/`) are health data in the same volume: the
daily archive below holds them with everything else (it archives the whole volume), so keep the archive and
its off-site copy as private as the database dump, which leaves the server only GPG-encrypted (`backup/README.md`, "The copy in the hotel").
They are not reachable under `/uploads/**`. An upload is up to 5 files of 10 MB, so the **host nginx** in
front of the site needs `client_max_body_size 60m;` (the default is 1 MB and the config here used to say
20m): add it to the `server` block that serves the site, then `sudo nginx -t && sudo systemctl reload nginx`.

### Uploads backup: install (once, by hand on the VPS)

`backup/uploads_backup.sh` archives the volume once a day to `/var/backups/sunsetbeach/uploads_YYYYMMDD_HHMMSS.tgz`
(+ a `.sha256`), reads the archive back before trusting it, puts an encrypted copy into `OFFSITE_DIR` / `RCLONE_REMOTE`
if those are set for the database backup, and rotates like the dumps (14 daily, 8 weekly, 12 monthly
- the same `KEEP_*`). It refuses to rotate anything if the volume suddenly holds no files while the
previous archive did (a recreated, empty volume is exactly the incident this is for), and refuses if
the volume does not exist. The `pg-backup` setup is assumed: scripts under `/opt/sunsetbeach/backup`,
settings in `/etc/sunsetbeach-backup.env`.

```bash
# 1. scripts (from the checkout; pg_backup.sh is already there)
sudo cp ~/sunset/sunset/backup/uploads_backup.sh ~/sunset/sunset/backup/check_uploads_backup_freshness.sh /opt/sunsetbeach/backup/
sudo chmod +x /opt/sunsetbeach/backup/uploads_backup.sh /opt/sunsetbeach/backup/check_uploads_backup_freshness.sh

# 2. settings: append the "Uploads volume backup" block of backup/pg_backup.env.example to the env file,
#    and make UPLOADS_VOLUME the real name from:  docker volume ls | grep uploads
sudoedit /etc/sunsetbeach-backup.env
sudo mkdir -p /var/backups/sunsetbeach && sudo chmod 700 /var/backups/sunsetbeach

# 3. systemd units: backup at 03:50 (after the database's 03:30), freshness check at 12:05
sudo cp ~/sunset/sunset/backup/systemd/uploads-backup.{service,timer} ~/sunset/sunset/backup/systemd/uploads-backup-check.{service,timer} /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now uploads-backup.timer uploads-backup-check.timer

# 4. run it once now and look at the result
sudo systemctl start uploads-backup.service
journalctl -u uploads-backup.service -n 20 --no-pager      # "wrote uploads_...tgz: N file(s)"
ls -l /var/backups/sunsetbeach
systemctl list-timers 'uploads-*'
```

After a script update, copy the script again (step 1); the units only change if their files do.
A failed night shows as a failed `uploads-backup.service`, a stale or missing archive as a failed
`uploads-backup-check.service`; each of them sends a Telegram message through `backup-alert@.service`
(`ALERT_TELEGRAM_*` in the env file, `backup/README.md`, section 4).

### Uploads backup: restore

```bash
cd /var/backups/sunsetbeach
sha256sum -c uploads_YYYYMMDD_HHMMSS.sha256          # the archive is intact
tar -tzf uploads_YYYYMMDD_HHMMSS.tgz | head          # looks like rooms/, spa-map/, ...
# an encrypted copy (from the hotel) first: gpg --decrypt uploads_....tgz.gpg > uploads_....tgz  (key held offline)
cd ~/sunset/sunset && docker compose stop backend
docker run --rm -v sunset_uploads:/data -v /var/backups/sunsetbeach:/backup:ro --entrypoint tar sunset-backend:latest   -xzf /backup/uploads_YYYYMMDD_HHMMSS.tgz -C /data
docker compose up -d backend && docker compose logs backend | grep "Uploads root"   # holds N file(s)
```

Restoring into a volume that still has files overwrites files of the same name and leaves the rest.
Before a risky deploy, take an extra archive by hand: `sudo systemctl start uploads-backup.service`.

If a plan or photo does 404 anyway, upload it again from the admin (Property map, Spa map, the
room's photos) - the screens say so when the image is missing.

## Overstay charges (V157, V158)

A guest still checked in after their check-out is charged for those nights (`OverstayChargeService`, see CLAUDE.md "Availability model"). Nothing needs doing by hand on deploy:
the migrations only add an enum value and an empty table, and **60 seconds after the backend starts** (then every 5 minutes) the sweep charges every night a checked-in guest is already past check-out - once each (a repeat run changes nothing), each night posted to the ledger dated that night. So for guests overdue at deploy time the balance on their booking, the Today board and the night audit rises by those nights at the room type's price, and Z120's Room Revenue rises with it. To see who will be affected beforehand: `SELECT id, "guestName", "checkOut" FROM "Booking" WHERE "occupancyStatus" = 'CHECKED_IN' AND status <> 'CANCELLED' AND "checkOut" < CURRENT_DATE;` (the night audit's "Missed departures" lists the same people). Rolling the code back leaves the rows and ledger entries in place (harmless, unread); to take a night off a guest, extend the stay over it or check them out.

## Database connections, and V201

`DB_POOL_SIZE` [30] is the number of connections the backend keeps to PostgreSQL (the library's own default of 10 ran out when many screens refreshed at once). Keep it well below the server's `max_connections` (100 by default), which backups and a manual `psql` share. V201 adds one empty table (addresses accounts have signed in from, as hashes); rolling the code back leaves it unread.

## Charges made after the room was paid

Until this release a POS charge put on a room that was already `PAID` showed as "settled outside" and nothing was owed for it (CLAUDE.md, "A charge made after the room was paid is owed"). Nothing is stored about it, so after the deploy those folios show the real balance by themselves: guests in the house at once, departed ones in the night audit's "Unpaid balances". No migration and no change to the books: the charge was posted to the ledger when the order was closed, its payment never was.

To see who it concerns, before or after the deploy (read only):

```sql
-- Read only. Bookings marked PAID whose POS charges came after the room was paid: what the old rule showed as owed,
-- and what is really owed.
WITH events AS (
  SELECT "bookingId" AS id, "createdAt" AS at, 0 AS ord, amount AS delta FROM "Payment" WHERE method = 'ROOM_CHARGE' AND "bookingId" IS NOT NULL
  UNION ALL
  SELECT "bookingId", "createdAt", 1, -amount FROM "FolioPayment"
), running AS (
  SELECT id, at, ord, sum(delta) OVER (PARTITION BY id ORDER BY at, ord ROWS UNBOUNDED PRECEDING) AS s FROM events
), unpaid AS ( -- charges still unpaid if a payment only ever covers charges made before it
  SELECT DISTINCT ON (id) id, s - least(0, min(s) OVER (PARTITION BY id)) AS charges_unpaid FROM running ORDER BY id, at DESC, ord DESC
), folio AS (
  SELECT b.id, b."guestName", b."checkIn", b."checkOut", b."occupancyStatus",
         b."totalPrice" + b."earlyDepartureFee" AS room,
         coalesce((SELECT sum(amount) FROM "Payment" p WHERE p."bookingId" = b.id AND p.method = 'ROOM_CHARGE'), 0) AS charges,
         coalesce((SELECT sum(amount) FROM "FolioPayment" f WHERE f."bookingId" = b.id), 0) AS paid,
         coalesce((SELECT sum(price) FROM "OverstayCharge" o WHERE o."bookingId" = b.id AND o."voidedAt" IS NULL), 0) AS overstay,
         coalesce(u.charges_unpaid, 0) AS charges_unpaid
  FROM "Booking" b LEFT JOIN unpaid u ON u.id = b.id
  WHERE b.status = 'PAID' AND b."occupancyStatus" <> 'NO_SHOW'
), owed AS (
  SELECT *, greatest(0, room + charges + overstay - paid - (room - least(room, paid - least(paid, charges)))) AS shown,
            greatest(0, room + charges + overstay - paid - (room - least(room, paid - (charges - charges_unpaid)))) AS really
  FROM folio
)
SELECT "guestName" AS guest, "checkIn" AS check_in, "checkOut" AS check_out, "occupancyStatus" AS state,
       room, charges, paid, shown AS shown_as_owed, really AS really_owed, id AS booking_id
FROM owed WHERE really > shown ORDER BY "checkOut" DESC;
```

A booking whose price was changed after such a charge also got a payment by method `OTHER` that nobody made (audit entry "... settled outside before the price change, recorded as a payment by method OTHER"). The query does not show those: compare such entries with the booking's restaurant charges by hand.
