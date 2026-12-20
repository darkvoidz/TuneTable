"""Posts a GitHub release to TuneTable's Discord server.

Run by .github/workflows/announce.yml. A stable release goes to #announcements
and a pre-release (a beta) to #beta-announcements, each through its channel's
webhook. Who is pinged:
  - a stable phone release: @everyone
  - a beta: the Beta Tester role, the people who signed up in #beta-signup
  - a desktop release (tag desktop-...): nobody, as it comes out with a phone
    release that already pinged

Environment:
  TAG                 the release's tag, e.g. v2.1 or v2.1-beta3
  GITHUB_REPOSITORY   owner/repo (set by Actions)
  GH_TOKEN            a token that can read the release
  WEBHOOK_STABLE      webhook URL for #announcements
  WEBHOOK_BETA        webhook URL for #beta-announcements
  BETA_ROLE_ID        the Beta Tester role's id
  BETA_FEEDBACK_CHANNEL_ID  #beta-testing's id, linked in beta posts
  PING                "false" to post without pinging anyone
  DRY_RUN             "true" to print the message instead of posting it
"""

import json
import os
import re
import sys
import urllib.error
import urllib.request

STABLE_COLOUR = 0xE8566C
BETA_COLOUR = 0x7B4DD6
EMBED_LIMIT = 4096
ICON = "https://raw.githubusercontent.com/darkvoidz/TuneTable/main/docs/readme/icon.png"
# Sections that make no sense in a chat post (file fingerprints and the like).
SKIP_SECTIONS = ("check your download",)


def request(url, body=None, headers=None):
    req = urllib.request.Request(url, data=json.dumps(body).encode() if body is not None else None,
                                 method="POST" if body is not None else "GET",
                                 headers={"User-Agent": "TuneTable release announcer", **(headers or {})})
    with urllib.request.urlopen(req) as r:
        text = r.read()
        return json.loads(text) if text else None


def notes_for_discord(markdown):
    """GitHub markdown to what Discord shows well: headings become bold lines."""
    out, skipping = [], False
    for line in markdown.replace("\r\n", "\n").split("\n"):
        heading = re.match(r"^#{1,6}\s+(.*)$", line)
        if heading:
            title = heading.group(1).strip()
            skipping = title.lower().startswith(SKIP_SECTIONS)
            if not skipping:
                out.append(f"**{title.strip('*')}**")
            continue
        if not skipping:
            out.append(line)
    return re.sub(r"\n{3,}", "\n\n", "\n".join(out)).strip()


def split_intro(text):
    """The first paragraph, if it's prose, and the rest."""
    parts = text.split("\n\n", 1)
    first = parts[0].strip()
    if first and not first.startswith(("**", "-", "*", "•")) and len(first) <= 700:
        return first, (parts[1] if len(parts) > 1 else "").strip()
    return "", text


def truncate(text, limit, more_link):
    if len(text) <= limit:
        return text
    cut = text[: limit - len(more_link) - 4]
    cut = cut[: cut.rfind("\n")] if "\n" in cut else cut
    return f"{cut.rstrip()}\n…\n{more_link}"


def main():
    tag = os.environ["TAG"]
    repo = os.environ["GITHUB_REPOSITORY"]
    release = request(f"https://api.github.com/repos/{repo}/releases/tags/{tag}",
                      headers={"Authorization": f"Bearer {os.environ['GH_TOKEN']}",
                               "Accept": "application/vnd.github+json"})
    if release.get("draft"):
        print(f"{tag} is a draft, not announcing it.")
        return

    beta = bool(release.get("prerelease"))
    desktop = tag.startswith("desktop-")
    webhook = os.environ.get("WEBHOOK_BETA" if beta else "WEBHOOK_STABLE", "").strip()
    dry_run = os.environ.get("DRY_RUN") == "true"
    if not webhook and not dry_run:
        secret = "DISCORD_WEBHOOK_BETA" if beta else "DISCORD_WEBHOOK_ANNOUNCEMENTS"
        print(f"::warning::{secret} isn't set, so {tag} wasn't announced on Discord.")
        return

    name = release.get("name") or f"TuneTable {tag}"
    url = release["html_url"]
    notes = notes_for_discord(release.get("body") or "")
    # Notes that open with the release's own title as a heading: drop it.
    first_line, _, after = notes.partition("\n")
    if first_line.startswith("**") and name.lower() in first_line.lower():
        notes = after.strip()
    intro, rest = split_intro(notes)

    ping, allowed = "", {"parse": []}
    if os.environ.get("PING", "true") != "false" and not desktop:
        if beta and os.environ.get("BETA_ROLE_ID"):
            ping = f"<@&{os.environ['BETA_ROLE_ID']}>\n"
            allowed = {"parse": [], "roles": [os.environ["BETA_ROLE_ID"]]}
        elif not beta:
            ping, allowed = "@everyone\n", {"parse": ["everyone"]}

    headline = f"🧪 **{name} is here**" if beta else f"🎉 **{name} is out!**"
    content = f"{ping}{headline}\n"
    if intro:
        if beta and "report" in intro.lower() and os.environ.get("BETA_FEEDBACK_CHANNEL_ID"):
            # "...please report anything that breaks." gets a place to report it.
            intro = re.sub(r"(report anything that breaks)\.", r"\1 in <#%s>." % os.environ["BETA_FEEDBACK_CHANNEL_ID"], intro)
        content += f"{intro}\n"
    content += f"\n📥 <{url}>"
    if beta and "report" not in intro.lower():
        feedback = os.environ.get("BETA_FEEDBACK_CHANNEL_ID")
        where = f"<#{feedback}>" if feedback else "the beta testing channel"
        content += f"\nIt's a beta, so please report anything that breaks in {where}."
    content = content[:2000]

    payload = {
        "username": "TuneTable",
        "avatar_url": ICON,
        "content": content,
        "allowed_mentions": allowed,
    }
    if rest:
        payload["embeds"] = [{
            "title": f"What's new in {name}",
            "url": url,
            "color": BETA_COLOUR if beta else STABLE_COLOUR,
            "description": truncate(rest, EMBED_LIMIT, f"[Read the full notes on GitHub]({url})"),
        }]

    if dry_run:
        print(json.dumps(payload, indent=2, ensure_ascii=False))
        return
    request(webhook + ("&" if "?" in webhook else "?") + "wait=true", payload,
            headers={"Content-Type": "application/json"})
    print(f"Announced {tag} in {'#beta-announcements' if beta else '#announcements'}"
          f"{' with a ping' if ping else ''}.")


if __name__ == "__main__":
    try:
        main()
    except urllib.error.HTTPError as e:
        # Never print the request: the webhook URL is a secret.
        sys.exit(f"Discord or GitHub refused the request: HTTP {e.code} {e.read().decode()[:300]}")
