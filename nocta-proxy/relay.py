#!/usr/bin/env python3
"""
Nocta mini proxy relay.

Listens to a random public relay topic and writes gift actions into
nocta_gifts.json through the GitHub API using the repository token that
GitHub Actions provides to this workflow. The APK only knows the topic and
never embeds a GitHub token.
"""
import base64
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request

ACTION_TOPIC = "nocta_act_9c4e2a7b1f6d8035b2e7c9a4d1f60835"
UPDATE_TOPIC = "nocta_upd_4f8b1d6a3e9c7025a1d8f4b6c2e90357"
REPO = "Frasick/Nocta"
FILE_NAME = "nocta_gifts.json"
API_URL = "https://api.github.com/repos/" + REPO + "/contents/" + FILE_NAME
PURGES = [
    "https://purge.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json",
]
AVATARS_FILE = "nocta_avatars.json"
GLOBAL_FILE = "nocta_global.json"
AVATARS_URL = "https://api.github.com/repos/" + REPO + "/contents/" + AVATARS_FILE
GLOBAL_URL = "https://api.github.com/repos/" + REPO + "/contents/" + GLOBAL_FILE
AVATARS_PURGE = "https://purge.jsdelivr.net/gh/Frasick/Nocta@main/" + AVATARS_FILE
GLOBAL_PURGE = "https://purge.jsdelivr.net/gh/Frasick/Nocta@main/" + GLOBAL_FILE
MAX_GIFTS = 60
BANNER_DIR = "nocta-banners"
TOKEN = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""

KINDS = {
    "plush_pepe", "durovs_cap", "heart_locket", "signet_ring", "swiss_watch",
    "toy_bear", "bunny_muffin", "nail_bracelet", "diamond_ring", "crystal_ball",
    "santa_hat", "electric_skull", "skull_flower", "jack_in_the_box", "spiced_wine",
    "desk_calendar", "jester_hat", "cupid_charm", "kissed_frog", "astral_shard",
    "hypno_lollipop", "snow_globe", "witch_hat", "mad_pumpkins", "perfume_bottle",
    "eternal_candle", "berries", "ginger_cookie", "star_notepad", "candy_cane",
}
BACKDROPS = {
    "midnight", "ocean", "sunset", "candy", "forest", "royal",
    "snow", "ember", "lavender", "gold",
}
PATTERNS = {
    "plain", "stars", "hearts", "ribbon", "confetti", "holo", "dots", "snow",
}
MODELS = {"classic", "rare", "epic", "legendary", "golden", "crafted"}
ATTRS = {"original", "lucky", "signed", "glow", "mythic"}


def log(message):
    print("[nocta-proxy] " + str(message), flush=True)


def github_request(method, url, payload=None):
    headers = {
        "Authorization": "Bearer " + TOKEN,
        "Accept": "application/vnd.github+json",
        "User-Agent": "nocta-proxy",
        "Content-Type": "application/json",
    }
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    request = urllib.request.Request(url, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=25) as response:
            return response.status, response.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as error:
        return error.code, error.read().decode("utf-8", "replace")


def get_state():
    code, body = github_request("GET", API_URL + "?ref=main&_=" + str(int(time.time() * 1000)))
    if code != 200:
        return None, None, "get http " + str(code)
    try:
        obj = json.loads(body)
        sha = obj.get("sha")
        content = base64.b64decode(obj.get("content", "") or "").decode("utf-8")
        root = json.loads(content) if content.strip() else {}
        if not isinstance(root, dict):
            root = {}
    except Exception as error:
        return None, None, "get json " + str(error)
    if not isinstance(root.get("premium"), list):
        root["premium"] = []
    if not isinstance(root.get("owners"), dict):
        root["owners"] = {}
    if not isinstance(root.get("stars"), dict):
        root["stars"] = {}
    root["updated"] = int(root.get("updated") or 0)
    return root, sha, None


def put_state(root, sha):
    content = json.dumps(root, ensure_ascii=False, indent=2) + "\n"
    payload = {
        "message": "nocta: gifts",
        "branch": "main",
        "content": base64.b64encode(content.encode("utf-8")).decode("ascii"),
    }
    if sha:
        payload["sha"] = sha
    return github_request("PUT", API_URL, payload)


def get_json_state(api_url, defaults):
    code, body = github_request("GET", api_url + "?ref=main&_=" + str(int(time.time() * 1000)))
    if code == 404:
        return dict(defaults), None, None
    if code != 200:
        return None, None, "get http " + str(code)
    try:
        obj = json.loads(body)
        sha = obj.get("sha")
        content = base64.b64decode(obj.get("content", "") or "").decode("utf-8")
        root = json.loads(content) if content.strip() else {}
        if not isinstance(root, dict):
            root = {}
    except Exception as error:
        return None, None, "get json " + str(error)
    for key, value in defaults.items():
        if key not in root or not isinstance(root.get(key), type(value)):
            root[key] = value
    return root, sha, None


def put_json_state(api_url, root, sha, message):
    content = json.dumps(root, ensure_ascii=False, indent=2) + "\n"
    payload = {
        "message": message,
        "branch": "main",
        "content": base64.b64encode(content.encode("utf-8")).decode("ascii"),
    }
    if sha:
        payload["sha"] = sha
    return github_request("PUT", api_url, payload)


def purge_url(url):
    try:
        urllib.request.urlopen(url, timeout=8).read()
    except Exception:
        pass


def ping_update(scope="gifts"):
    body = json.dumps({
        "event": "updated",
        "scope": scope,
        "ts": int(time.time() * 1000),
    }).encode("utf-8")
    try:
        request = urllib.request.Request(
            "https://ntfy.sh/" + UPDATE_TOPIC,
            data=body,
            method="POST",
            headers={
                "Content-Type": "application/json",
                "Firebase": "no",
                "User-Agent": "nocta-proxy",
            },
        )
        with urllib.request.urlopen(request, timeout=12) as response:
            response.read()
    except Exception as error:
        log("ping failed: " + str(error))


SAFE_KEY_RE = re.compile(r"^[A-Za-z0-9_./-]{1,96}$")


def clean_key(value, fallback):
    text = str(value or "").strip()
    if SAFE_KEY_RE.match(text):
        return text
    return fallback


def normalize_gift(raw, from_id):
    if not isinstance(raw, dict):
        return None
    kind = clean_key(raw.get("kind"), "")
    if not kind:
        return None
    backdrop = clean_key(raw.get("backdrop"), "midnight-blue")
    pattern = clean_key(raw.get("pattern"), "plain")
    model = clean_key(raw.get("model"), "classic")
    attr = clean_key(raw.get("attr"), "original")
    try:
        ts = int(raw.get("ts") or 0)
    except Exception:
        ts = 0
    if ts <= 0:
        ts = int(time.time() * 1000)
    try:
        sender = int(raw.get("from") or 0)
    except Exception:
        sender = 0
    if sender <= 0:
        sender = max(0, from_id)
    if sender < 0:
        sender = 0
    try:
        level = int(raw.get("level") or 0)
    except Exception:
        level = 0
    level = max(0, min(level, 999))
    upgraded = bool(raw.get("isUpgraded")) or level > 0
    try:
        number = int(raw.get("number") or 0)
    except Exception:
        number = 0
    if number < 0:
        number = 0
    traits = str(raw.get("traits") or "").replace("|", "").replace("\n", "").replace("\r", "")[:4000]
    from_name = " ".join(str(raw.get("fromName") or "").replace("|", " ").split())[:128]
    from_username = " ".join(str(raw.get("fromUsername") or "").replace("|", " ").split()).lstrip("@")[:64]
    result = {
        "kind": kind,
        "backdrop": backdrop,
        "pattern": pattern,
        "model": model,
        "attr": attr,
        "from": sender,
        "ts": ts,
    }
    if level > 0:
        result["level"] = level
    if upgraded:
        result["isUpgraded"] = True
    if number > 0:
        result["number"] = number
    if traits:
        result["traits"] = traits
    if from_name:
        result["fromName"] = from_name
    if from_username:
        result["fromUsername"] = from_username
    return result

def process_action(payload):
    try:
        to_id = int(payload.get("to") or 0)
        from_id = int(payload.get("from") or 0)
    except Exception:
        return
    if to_id <= 0:
        return
    gift = normalize_gift(payload.get("gift"), from_id)
    if gift is None:
        log("bad gift in action")
        return
    if from_id <= 0:
        gift["from"] = 0

    for attempt in range(4):
        root, sha, error = get_state()
        if error:
            log(error)
            return
        owners = root.get("owners")
        if not isinstance(owners, dict):
            owners = {}
        key = str(to_id)
        gifts = owners.get(key)
        if not isinstance(gifts, list):
            gifts = []
        duplicate = False
        for item in gifts:
            if not isinstance(item, dict):
                continue
            if item.get("kind") == gift["kind"] and int(item.get("ts") or 0) == gift["ts"]:
                item_from = int(item.get("from") or 0)
                if item_from <= 0 or gift["from"] <= 0 or item_from == gift["from"]:
                    duplicate = True
                    break
        if duplicate:
            log("duplicate skipped for " + key)
            ping_update()
            return
        gifts.append(gift)
        if len(gifts) > MAX_GIFTS:
            gifts = gifts[-MAX_GIFTS:]
        owners[key] = gifts
        root["owners"] = owners
        root["updated"] = int(time.time() * 1000)
        code, body = put_state(root, sha)
        if 200 <= code < 300:
            log("wrote " + gift["kind"] + " for " + key + " from " + str(gift["from"]))
            for purge in PURGES:
                try:
                    urllib.request.urlopen(purge, timeout=8).read()
                except Exception:
                    pass
            ping_update()
            return
        if code in (409, 422):
            time.sleep(0.4 * (attempt + 1))
            continue
        log("put http " + str(code) + ": " + str(body)[:200])
        return
    log("gave up after conflicts")


def process_upgrade(payload):
    try:
        owner = int(payload.get("owner") or 0)
    except Exception:
        return
    if owner <= 0:
        return
    gift = normalize_gift(payload.get("gift"), owner)
    if gift is None:
        log("bad gift in upgrade")
        return
    for attempt in range(4):
        root, sha, error = get_state()
        if error:
            log(error)
            return
        owners = root.get("owners")
        if not isinstance(owners, dict):
            owners = {}
        key = str(owner)
        gifts = owners.get(key)
        if not isinstance(gifts, list):
            gifts = []
        replaced = False
        kept = []
        for item in gifts:
            if not isinstance(item, dict):
                kept.append(item)
                continue
            matches = item.get("kind") == gift["kind"] and int(item.get("ts") or 0) == gift["ts"]
            if matches:
                item_from = int(item.get("from") or 0)
                if item_from > 0 and gift["from"] > 0 and item_from != gift["from"]:
                    matches = False
            if matches:
                if not replaced:
                    kept.append(gift)
                    replaced = True
                # Collapse every old plain/upgraded duplicate of this collectible.
            else:
                kept.append(item)
        gifts = kept
        if not replaced:
            gifts.append(gift)
        if len(gifts) > MAX_GIFTS:
            gifts = gifts[-MAX_GIFTS:]
        owners[key] = gifts
        root["owners"] = owners
        root["updated"] = int(time.time() * 1000)
        code, body = put_state(root, sha)
        if 200 <= code < 300:
            log("upgraded " + gift["kind"] + " for " + key + " level=" + str(gift.get("level") or 0))
            for purge in PURGES:
                try:
                    urllib.request.urlopen(purge, timeout=8).read()
                except Exception:
                    pass
            ping_update()
            return
        if code in (409, 422):
            time.sleep(0.4 * (attempt + 1))
            continue
        log("upgrade put http " + str(code) + ": " + str(body)[:200])
        return
    log("upgrade gave up after conflicts")


def process_banner(payload, attachment):
    try:
        user_id = int(payload.get("user") or 0)
    except Exception:
        return
    if user_id <= 0 or not isinstance(attachment, dict):
        log("bad banner action")
        return
    url = str(attachment.get("url") or "")
    if not url.startswith("https://ntfy.sh/file/"):
        log("bad banner attachment url")
        return
    try:
        with urllib.request.urlopen(url, timeout=20) as response:
            data = response.read(2 * 1024 * 1024 + 1)
    except Exception as error:
        log("banner download failed: " + str(error))
        return
    if len(data) < 64 or len(data) > 2 * 1024 * 1024 or not data.startswith(b"\xff\xd8\xff"):
        log("banner is not a jpeg or too big")
        return
    path = BANNER_DIR + "/" + str(user_id) + ".jpg"
    url_api = "https://api.github.com/repos/" + REPO + "/contents/" + path
    sha = None
    code, body = github_request("GET", url_api + "?ref=main&_=" + str(int(time.time() * 1000)))
    if code == 200:
        try:
            sha = json.loads(body).get("sha")
        except Exception:
            sha = None
    elif code != 404:
        log("banner get http " + str(code))
        return
    put = {
        "message": "nocta: banner " + str(user_id),
        "branch": "main",
        "content": base64.b64encode(data).decode("ascii"),
    }
    if sha:
        put["sha"] = sha
    for attempt in range(4):
        code, body = github_request("PUT", url_api, put)
        if 200 <= code < 300:
            log("wrote banner for " + str(user_id) + " bytes=" + str(len(data)))
            try:
                urllib.request.urlopen("https://purge.jsdelivr.net/gh/Frasick/Nocta@main/" + path, timeout=8).read()
            except Exception:
                pass
            ping_update("banners")
            return
        if code in (409, 422):
            time.sleep(0.4 * (attempt + 1))
            c2, b2 = github_request("GET", url_api + "?ref=main&_=" + str(int(time.time() * 1000)))
            if c2 == 200:
                try:
                    put["sha"] = json.loads(b2).get("sha")
                except Exception:
                    pass
            continue
        log("banner put http " + str(code) + ": " + str(body)[:200])
        return
    log("banner gave up after conflicts")


def process_avatar_shape(payload):
    try:
        user_id = int(payload.get("user") or 0)
        shape = int(payload.get("shape") or 0)
    except Exception:
        return
    if user_id <= 0 or shape < 0 or shape > 11:
        log("bad avatar shape action")
        return
    for attempt in range(5):
        root, sha, error = get_json_state(AVATARS_URL, {"shapes": {}, "updated": 0})
        if error:
            log("avatar " + error)
            return
        shapes = root.get("shapes")
        if not isinstance(shapes, dict):
            shapes = {}
        key = str(user_id)
        if shapes.get(key) == shape:
            log("avatar shape already " + key + "=" + str(shape))
            ping_update("avatars")
            return
        shapes[key] = shape
        if len(shapes) > 5000:
            shapes = dict(list(shapes.items())[-5000:])
        root["shapes"] = shapes
        root["updated"] = int(time.time() * 1000)
        code, body = put_json_state(AVATARS_URL, root, sha, "nocta: avatar shape " + key)
        if 200 <= code < 300:
            log("wrote avatar shape " + key + "=" + str(shape))
            purge_url(AVATARS_PURGE)
            ping_update("avatars")
            return
        if code in (409, 422):
            time.sleep(0.4 * (attempt + 1))
            continue
        log("avatar put http " + str(code) + ": " + str(body)[:200])
        return
    log("avatar gave up after conflicts")


def process_global(payload):
    try:
        effect = int(payload.get("effect") or 0)
        density = int(payload.get("density") or 55)
        speed = int(payload.get("speed") or 50)
        tint = int(payload.get("tint") or 0)
        action_ts = int(payload.get("ts") or 0)
    except Exception:
        return
    effect = max(0, min(11, effect))
    density = max(10, min(100, density))
    speed = max(10, min(100, speed))
    tint = max(0, min(11, tint))
    for attempt in range(5):
        root, sha, error = get_json_state(GLOBAL_URL, {"updated": 0})
        if error:
            log("global " + error)
            return
        current_ts = int(root.get("ts") or 0)
        if action_ts > 0 and current_ts > action_ts:
            log("global stale action skipped")
            ping_update("global")
            return
        if action_ts > 0 and current_ts == action_ts and root.get("effect") == effect and root.get("density") == density and root.get("speed") == speed and root.get("tint") == tint:
            log("global already applied")
            ping_update("global")
            return
        root["effect"] = effect
        root["density"] = density
        root["speed"] = speed
        root["tint"] = tint
        root["ts"] = action_ts or int(time.time() * 1000)
        root["updated"] = int(time.time() * 1000)
        code, body = put_json_state(GLOBAL_URL, root, sha, "nocta: global effect")
        if 200 <= code < 300:
            log("wrote global effect=" + str(effect) + " density=" + str(density) + " speed=" + str(speed) + " tint=" + str(tint))
            purge_url(GLOBAL_PURGE)
            ping_update("global")
            return
        if code in (409, 422):
            time.sleep(0.4 * (attempt + 1))
            continue
        log("global put http " + str(code) + ": " + str(body)[:200])
        return
    log("global gave up after conflicts")


def main():
    if not TOKEN:
        log("GH_TOKEN is missing")
        sys.exit(1)
    log("relay started")
    while True:
        try:
            url = "https://ntfy.sh/" + ACTION_TOPIC + "/json?since=12h"
            request = urllib.request.Request(url, headers={
                "Accept": "application/x-ndjson",
                "User-Agent": "nocta-proxy",
            })
            with urllib.request.urlopen(request, timeout=180) as response:
                for raw in response:
                    line = raw.decode("utf-8", "replace").strip()
                    if not line:
                        continue
                    try:
                        event = json.loads(line)
                    except Exception:
                        continue
                    if event.get("event") != "message":
                        continue
                    message = event.get("message") or ""
                    try:
                        payload = json.loads(message)
                    except Exception:
                        continue
                    if not isinstance(payload, dict):
                        continue
                    action = payload.get("action")
                    if action == "send_gift":
                        process_action(payload)
                    elif action == "upgrade_gift":
                        process_upgrade(payload)
                    elif action == "banner":
                        if abs(time.time() - float(event.get("time") or 0)) <= 1800:
                            process_banner(payload, event.get("attachment") or {})
                        else:
                            log("skipped stale banner action")
                    elif action == "set_avatar_shape":
                        process_avatar_shape(payload)
                    elif action == "set_global":
                        process_global(payload)
                    elif action == "ping":
                        ping_update()
        except Exception as error:
            log("stream error: " + str(error))
        time.sleep(2)


if __name__ == "__main__":
    main()
