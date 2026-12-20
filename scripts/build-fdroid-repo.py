#!/usr/bin/env python3
"""Build and verify a signed static F-Droid repository (Index v1 + v2) for GitHub Pages."""

import argparse
import hashlib
import html
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
from pathlib import Path

APP_ID = "com.bp.pixel_ims_apn_tuner"
DEFAULT_GH_REPO = "4plashy-disprized/pixel-ims-apn-tuner"
DEFAULT_KEY_ALIAS = "pixelimsapntuner"
EXPECTED_LOCALES = {
    "be", "de-DE", "en-US", "es-ES", "fil", "fr-FR", "id", "ja-JP",
    "ko-KR", "ms", "pt-BR", "ru-RU", "uk", "zh-CN", "zh-TW",
}


def resolve_java_home() -> str | None:
    if os.environ.get("JAVA_HOME") and Path(os.environ["JAVA_HOME"], "bin", "java").is_file():
        return os.environ["JAVA_HOME"]
    for cand in (Path.home() / ".local" / "jdk25", Path.home() / ".local" / "jdk21"):
        if (cand / "bin" / "java").is_file():
            return str(cand)
    java_bin = shutil.which("java")
    if java_bin:
        return str(Path(java_bin).resolve().parent.parent)
    return None


def resolve_android_sdk() -> Path:
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(var)
        if val and Path(val).is_dir():
            return Path(val)
    for cand in (Path.home() / "Android" / "Sdk", Path.home() / "Library" / "Android" / "sdk"):
        if cand.is_dir():
            return cand
    raise SystemExit("ERROR: ANDROID_HOME / ANDROID_SDK_ROOT not found.")


def find_build_tool(sdk: Path, tool: str) -> Path:
    bt_root = sdk / "build-tools"
    if bt_root.is_dir():
        for d in sorted(bt_root.iterdir(), reverse=True):
            cand = d / tool
            if cand.is_file() and os.access(cand, os.X_OK):
                return cand
    raise SystemExit(f"ERROR: No executable {tool} found under {bt_root}")


def inspect_apk(aapt2: Path, apk_path: Path, env: dict[str, str]) -> tuple[int, str, str]:
    out = subprocess.check_output(
        [str(aapt2), "dump", "badging", str(apk_path)],
        env=env,
        text=True,
        errors="replace",
    )
    first = out.splitlines()[0] if out else ""
    pkg = re.search(r"name='([^']+)'", first)
    vcode = re.search(r"versionCode='([0-9]+)'", first)
    vname = re.search(r"versionName='([^']+)'", first)
    if not pkg or pkg.group(1) != APP_ID or not vcode or not vname:
        raise SystemExit(f"ERROR: Unexpected APK badging for {apk_path}: {first}")
    sha256 = hashlib.sha256(apk_path.read_bytes()).hexdigest()
    return int(vcode.group(1)), vname.group(1), sha256


def fetch_github_release_apks(gh_repo: str, max_releases: int, dest_dir: Path) -> list[Path]:
    url = f"https://api.github.com/repos/{gh_repo}/releases?per_page=20"
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "pixel-ims-fdroid-builder"}
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=30) as resp:
        releases = json.loads(resp.read().decode("utf-8"))

    downloaded: list[Path] = []
    for rel in releases:
        if rel.get("draft") or rel.get("prerelease"):
            continue
        apk_assets = [a for a in rel.get("assets", []) if a.get("name", "").endswith(".apk")]
        if not apk_assets:
            continue
        asset = apk_assets[0]
        target = dest_dir / asset["name"]
        dl_headers = {"User-Agent": "pixel-ims-fdroid-builder"}
        if token:
            dl_headers["Authorization"] = f"Bearer {token}"
        dl_req = urllib.request.Request(asset["browser_download_url"], headers=dl_headers)
        with urllib.request.urlopen(dl_req, timeout=60) as r, open(target, "wb") as f:
            shutil.copyfileobj(r, f)
        downloaded.append(target)
        if len(downloaded) >= max_releases:
            break
    return downloaded


def resolve_keystore() -> tuple[Path, str, str, str]:
    ks_path = Path(
        os.environ.get("KEYSTORE_PATH")
        or (Path.home() / ".android" / "pixel-ims-apn-tuner.keystore")
    )
    ks_pass = os.environ.get("KEYSTORE_PASS", "")
    if not ks_pass:
        pass_file = Path(
            os.environ.get("KEYSTORE_PASS_FILE")
            or (Path.home() / ".android" / "pixel-ims-apn-tuner.ks.pass")
        )
        if pass_file.is_file():
            ks_pass = pass_file.read_text(encoding="utf-8").strip()
    if not ks_path.is_file() or not ks_pass:
        raise SystemExit("ERROR: Signing keystore or KEYSTORE_PASS is missing.")
    key_pass = os.environ.get("KEY_PASS") or ks_pass
    key_alias = os.environ.get("KEY_ALIAS") or DEFAULT_KEY_ALIAS
    return ks_path, ks_pass, key_pass, key_alias


def yaml_quote(val: str) -> str:
    return "'" + val.replace("'", "''") + "'"


def build_landing_html(
    pages_url: str,
    gh_repo: str,
    fingerprint: str,
    latest_ver: str,
    latest_apk_name: str,
) -> str:
    repo_url = f"{pages_url.rstrip('/')}/fdroid/repo"
    fp_URL = f"{repo_url}?fingerprint={fingerprint}"
    fdroid_scheme = re.sub(r"^https://", "fdroidrepos://", fp_URL)
    fdroid_link = f"https://fdroid.link/#{fp_URL}"
    spaced_fp = " ".join(fingerprint[i : i + 2] for i in range(0, len(fingerprint), 2))
    esc_repo = html.escape(repo_url)
    esc_ver = html.escape(latest_ver)
    esc_apk = html.escape(f"fdroid/repo/{latest_apk_name}")
    esc_gh = html.escape(f"https://github.com/{gh_repo}")
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Pixel IMS &amp; APN Tuner — F-Droid Repository</title>
  <meta name="description" content="Official F-Droid repository for Pixel IMS &amp; APN Tuner (F-Droid, Droid-ify, Neo Store).">
  <link rel="icon" type="image/png" href="fdroid/repo/icons/icon.png">
  <style>
    :root {{
      color-scheme: light dark;
      --bg: #f6f8fa;
      --card: #ffffff;
      --fg: #1f2328;
      --muted: #59636e;
      --border: #d1d9e0;
      --accent: #1a73e8;
      --accent-fg: #ffffff;
      --code-bg: #eff2f5;
    }}
    @media (prefers-color-scheme: dark) {{
      :root {{
        --bg: #0d1117;
        --card: #161b22;
        --fg: #e6edf3;
        --muted: #8b949e;
        --border: #30363d;
        --accent: #4493f8;
        --accent-fg: #0d1117;
        --code-bg: #21262d;
      }}
    }}
    * {{ box-sizing: border-box; }}
    body {{
      margin: 0;
      padding: 24px 16px;
      font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif;
      background: var(--bg);
      color: var(--fg);
      line-height: 1.5;
      display: flex;
      justify-content: center;
    }}
    main {{
      max-width: 640px;
      width: 100%;
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 28px 24px;
    }}
    .hdr {{
      display: flex;
      align-items: center;
      gap: 16px;
      margin-bottom: 16px;
    }}
    .hdr img {{
      width: 64px;
      height: 64px;
      border-radius: 14px;
    }}
    h1 {{
      font-size: 1.35rem;
      margin: 0 0 4px 0;
    }}
    .sub {{
      color: var(--muted);
      font-size: 0.92rem;
      margin: 0;
    }}
    .btns {{
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
      margin: 20px 0;
    }}
    .btn {{
      display: inline-flex;
      align-items: center;
      justify-content: center;
      padding: 10px 18px;
      border-radius: 10px;
      font-weight: 600;
      font-size: 0.95rem;
      text-decoration: none;
      border: 1px solid var(--border);
      color: var(--fg);
      background: var(--code-bg);
    }}
    .btn-primary {{
      background: var(--accent);
      color: var(--accent-fg);
      border-color: transparent;
    }}
    .box {{
      background: var(--code-bg);
      border: 1px solid var(--border);
      border-radius: 10px;
      padding: 12px 14px;
      margin-top: 14px;
      font-size: 0.85rem;
      word-break: break-all;
    }}
    .box strong {{
      display: block;
      margin-bottom: 4px;
      color: var(--muted);
      font-size: 0.78rem;
      text-transform: uppercase;
      letter-spacing: 0.04em;
    }}
    code {{
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    }}
    .qr {{
      text-align: center;
      margin-top: 20px;
    }}
    .qr img {{
      width: 168px;
      height: 168px;
      border-radius: 8px;
      background: #fff;
      padding: 6px;
      border: 1px solid var(--border);
    }}
    footer {{
      margin-top: 20px;
      padding-top: 14px;
      border-top: 1px solid var(--border);
      font-size: 0.85rem;
      color: var(--muted);
      display: flex;
      justify-content: space-between;
      flex-wrap: wrap;
      gap: 8px;
    }}
    footer a {{ color: var(--accent); text-decoration: none; }}
  </style>
</head>
<body>
  <main>
    <div class="hdr">
      <img src="fdroid/repo/icons/icon.png" alt="Pixel IMS &amp; APN Tuner icon">
      <div>
        <h1>Pixel IMS &amp; APN Tuner</h1>
        <p class="sub">Official F-Droid repository · Latest release: v{esc_ver}</p>
      </div>
    </div>
    <p>Add this repository to <strong>F-Droid</strong>, <strong>Droid-ify</strong>, or <strong>Neo Store</strong> to install and receive verified automatic updates signed with the upstream release key.</p>
    <div class="btns">
      <a class="btn btn-primary" href="{html.escape(fdroid_scheme)}">Add to F-Droid / Droid-ify / Neo Store</a>
      <a class="btn" href="{html.escape(fdroid_link)}">Open via fdroid.link</a>
      <a class="btn" href="{esc_apk}">Download APK (v{esc_ver})</a>
    </div>
    <div class="box">
      <strong>Repository URL</strong>
      <code>{esc_repo}</code>
    </div>
    <div class="box">
      <strong>Signing Key Fingerprint (SHA-256)</strong>
      <code>{spaced_fp}</code>
    </div>
    <div class="qr">
      <img src="fdroid/repo/index.png" alt="F-Droid repository QR code">
    </div>
    <footer>
      <span>License: MIT</span>
      <a href="{esc_gh}">GitHub Source &amp; Documentation →</a>
    </footer>
  </main>
</body>
</html>
"""


def copy_deref_tree(src: Path, dst: Path) -> None:
    dst.mkdir(parents=True, exist_ok=True)
    for item in sorted(src.iterdir()):
        target = dst / item.name
        if item.is_dir():
            copy_deref_tree(item, target)
            target.chmod(0o755)
        elif item.is_file():
            shutil.copyfile(item, target, follow_symlinks=True)
            target.chmod(0o644)


def verify_generated_site(
    site_dir: Path,
    expected_fp: str,
    expected_vcodes: set[int],
    newest_vcode: int,
    env: dict[str, str],
) -> None:
    for forbidden in site_dir.rglob("*"):
        if forbidden.name in ("config.yml", "keystore.p12") or forbidden.suffix in (".keystore", ".jks", ".p12", ".pass"):
            raise SystemExit(f"SECURITY ERROR: Secret file leaked into output site: {forbidden}")

    repo_dir = site_dir / "fdroid" / "repo"
    for req in ("entry.jar", "index-v2.json", "index-v1.jar", "index-v1.json", "index.jar", "index.html", "index.png"):
        p = repo_dir / req
        if not p.is_file() or p.stat().st_size == 0:
            raise SystemExit(f"ERROR: Missing or empty generated repository file: {p}")

    jarsigner_bin = shutil.which("jarsigner", path=env.get("PATH")) or "jarsigner"
    keytool_bin = shutil.which("keytool", path=env.get("PATH")) or "keytool"
    with tempfile.TemporaryDirectory(prefix="fdroid-verify-") as vtmp:
        sec_file = Path(vtmp) / "java.security"
        sec_file.write_text("jdk.jar.disabledAlgorithms=MD2, RSA keySize < 1024\n", encoding="utf-8")
        for jar_name, legacy_sha1 in (("entry.jar", False), ("index-v1.jar", True), ("index.jar", True)):
            jar_path = repo_dir / jar_name
            cmd = [jarsigner_bin]
            if legacy_sha1:
                cmd.append(f"-J-Djava.security.properties={sec_file}")
            cmd.extend(["-strict", "-verify", str(jar_path)])
            res = subprocess.run(
                cmd,
                env=env,
                stdout=subprocess.PIPE,
                stderr=subprocess.STDOUT,
                text=True,
                errors="replace",
            )
            if res.returncode not in (0, 4) or "jar verified" not in res.stdout:
                raise SystemExit(f"ERROR: JAR signature verification failed for {jar_name}:\n{res.stdout}")

            cert_out = subprocess.check_output(
                [keytool_bin, "-printcert", "-jarfile", str(jar_path)],
                env=env,
                text=True,
                errors="replace",
            )
            m_sha = re.search(r"SHA256:\s*([0-9A-Fa-f:]+)", cert_out)
            if not m_sha:
                raise SystemExit(f"ERROR: Could not read SHA-256 signer from {jar_name}")
            jar_fp = m_sha.group(1).replace(":", "").upper()
            if jar_fp != expected_fp:
                raise SystemExit(f"ERROR: {jar_name} fingerprint {jar_fp} != expected {expected_fp}")

    v2 = json.loads((repo_dir / "index-v2.json").read_text(encoding="utf-8"))
    pkg = v2.get("packages", {}).get(APP_ID)
    if not pkg:
        raise SystemExit(f"ERROR: Package {APP_ID} missing from index-v2.json")

    meta = pkg.get("metadata", {})
    names = set(meta.get("name", {}).keys())
    summaries = set(meta.get("summary", {}).keys())
    descs = set(meta.get("description", {}).keys())
    missing_locales = EXPECTED_LOCALES - (names & summaries & descs)
    if missing_locales:
        raise SystemExit(f"ERROR: Missing localized metadata in index-v2.json: {sorted(missing_locales)}")

    versions = pkg.get("versions", {})
    found_vcodes = {v["manifest"]["versionCode"] for v in versions.values()}
    if found_vcodes != expected_vcodes:
        raise SystemExit(f"ERROR: Indexed versionCodes {found_vcodes} != expected {expected_vcodes}")

    newest_entry = next(v for v in versions.values() if v["manifest"]["versionCode"] == newest_vcode)
    whats_new_locales = set(newest_entry.get("whatsNew", {}).keys())
    if EXPECTED_LOCALES - whats_new_locales:
        raise SystemExit(
            f"ERROR: Missing whatsNew locales in index-v2.json for {newest_vcode}: "
            f"{sorted(EXPECTED_LOCALES - whats_new_locales)}"
        )

    v1_data = json.loads((repo_dir / "index-v1.json").read_text(encoding="utf-8"))
    v1_apks = v1_data.get("packages", {}).get(APP_ID, [])
    if len(v1_apks) != len(expected_vcodes):
        raise SystemExit(f"ERROR: index-v1.json has {len(v1_apks)} APKs, expected {len(expected_vcodes)}")


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gh-repo", default=os.environ.get("GITHUB_REPOSITORY") or DEFAULT_GH_REPO)
    parser.add_argument("--pages-url", default="")
    parser.add_argument("--max-releases", type=int, default=3)
    parser.add_argument("--apk-dir", default="", help="Optional local directory of .apk files (skips GitHub download)")
    parser.add_argument("--extra-apk", default="", help="Optional freshly built .apk to include")
    parser.add_argument("--out-dir", default=str(repo_root / "build" / "fdroid-site"))
    args = parser.parse_args()

    owner, repo_name = args.gh_repo.split("/", 1)
    pages_url = args.pages_url or f"https://{owner.lower()}.github.io/{repo_name}"

    sdk = resolve_android_sdk()
    aapt2 = find_build_tool(sdk, "aapt2")
    ks_path, ks_pass, key_pass, key_alias = resolve_keystore()

    env = os.environ.copy()
    java_home = resolve_java_home()
    if java_home:
        env["JAVA_HOME"] = java_home
        env["PATH"] = f"{java_home}/bin:{env.get('PATH', '')}"
    env["ANDROID_HOME"] = str(sdk)
    env["ANDROID_SDK_ROOT"] = str(sdk)

    fdroid_bin = shutil.which("fdroid", path=env.get("PATH"))
    fdroid_cmd = [fdroid_bin] if fdroid_bin else [sys.executable, "-m", "fdroidserver"]

    out_dir = Path(args.out_dir).resolve()
    if out_dir.exists():
        shutil.rmtree(out_dir)

    with tempfile.TemporaryDirectory(prefix="fdroid-work-") as tmp:
        work = Path(tmp)
        (work / "repo").mkdir()
        (work / "metadata").mkdir()
        if (repo_root / "fdroid" / "config").is_dir():
            shutil.copytree(repo_root / "fdroid" / "config", work / "config")
        dl_dir = work / "downloads"
        dl_dir.mkdir()

        candidates: list[Path] = []
        if args.extra_apk:
            ep = Path(args.extra_apk).resolve()
            if ep.is_file():
                candidates.append(ep)
        if args.apk_dir:
            candidates.extend(sorted(Path(args.apk_dir).resolve().glob("*.apk")))
        else:
            candidates.extend(fetch_github_release_apks(args.gh_repo, args.max_releases, dl_dir))

        if not candidates:
            raise SystemExit("ERROR: No release APKs found to index.")

        by_vcode: dict[int, tuple[str, str, Path]] = {}
        seen_hashes: set[str] = set()
        for cand in candidates:
            vcode, vname, sha = inspect_apk(aapt2, cand, env)
            if vcode in by_vcode or sha in seen_hashes:
                continue
            by_vcode[vcode] = (vname, sha, cand)
            seen_hashes.add(sha)

        top_vcodes = sorted(by_vcode.keys(), reverse=True)[: args.max_releases]
        newest_vcode = top_vcodes[0]
        newest_vname, _, _ = by_vcode[newest_vcode]
        newest_apk_name = f"{APP_ID}_{newest_vcode}.apk"

        for vc in top_vcodes:
            vname, _, src_apk = by_vcode[vc]
            dst_name = f"{APP_ID}_{vc}.apk"
            shutil.copyfile(src_apk, work / "repo" / dst_name)
            if vc == newest_vcode:
                newest_apk_name = dst_name

        base_meta = (repo_root / "fdroid" / "metadata" / f"{APP_ID}.yml").read_text(encoding="utf-8")
        builds_yaml = "\nBuilds:\n" + "".join(
            f"  - versionName: {yaml_quote(by_vcode[vc][0])}\n    versionCode: {vc}\n"
            for vc in sorted(top_vcodes)
        )
        full_meta = (
            base_meta.rstrip()
            + "\n"
            + builds_yaml
            + f"\nCurrentVersion: {yaml_quote(newest_vname)}\nCurrentVersionCode: {newest_vcode}\n"
        )
        (work / "metadata" / f"{APP_ID}.yml").write_text(full_meta, encoding="utf-8")

        pkg_build_dir = work / "build" / APP_ID
        pkg_build_dir.mkdir(parents=True)
        os.symlink(repo_root / "fastlane", pkg_build_dir / "fastlane")

        icon_src = repo_root / "fastlane" / "metadata" / "android" / "en-US" / "images" / "icon.png"
        shutil.copyfile(icon_src, work / "icon.png")

        local_ks = work / "keystore.p12"
        shutil.copyfile(ks_path, local_ks)
        local_ks.chmod(0o600)

        repo_url = f"{pages_url.rstrip('/')}/fdroid/repo"
        cfg_lines = [
            f"sdk_path: {yaml_quote(str(sdk))}",
            f"repo_url: {yaml_quote(repo_url)}",
            "repo_name: 'Pixel IMS & APN Tuner'",
            "repo_icon: 'icon.png'",
            "repo_description: >-",
            "  Official F-Droid repository for Pixel IMS & APN Tuner.",
            "  Serves verified upstream-signed APKs directly from GitHub Releases.",
            "archive_older: 0",
            f"keystore: {yaml_quote(str(local_ks))}",
            f"repo_keyalias: {yaml_quote(key_alias)}",
            f"keystorepass: {yaml_quote(ks_pass)}",
            f"keypass: {yaml_quote(key_pass)}",
            "keydname: 'CN=Pixel IMS APN Tuner, O=PixelIMS, C=US'",
        ]
        cfg_file = work / "config.yml"
        cfg_file.write_text("\n".join(cfg_lines) + "\n", encoding="utf-8")
        cfg_file.chmod(0o600)

        subprocess.run([*fdroid_cmd, "update", "--pretty"], cwd=work, env=env, check=True)

        # Extract the exact uppercase SHA-256 fingerprint from the generated index.html
        gen_html = (work / "repo" / "index.html").read_text(encoding="utf-8")
        m_fp = re.search(r"fingerprint=([0-9A-F]{64})", gen_html)
        if not m_fp:
            raise SystemExit("ERROR: Could not extract repository fingerprint from generated index.html")
        fingerprint = m_fp.group(1)

        copy_deref_tree(work / "repo", out_dir / "fdroid" / "repo")
        # Ensure icons/icon.png exists at a stable path for the landing page
        icons_dir = out_dir / "fdroid" / "repo" / "icons"
        icons_dir.mkdir(parents=True, exist_ok=True)
        if not (icons_dir / "icon.png").is_file():
            shutil.copyfile(icon_src, icons_dir / "icon.png")
            (icons_dir / "icon.png").chmod(0o644)

        (out_dir / ".nojekyll").write_text("", encoding="utf-8")
        (out_dir / ".nojekyll").chmod(0o644)
        landing = build_landing_html(pages_url, args.gh_repo, fingerprint, newest_vname, newest_apk_name)
        (out_dir / "index.html").write_text(landing, encoding="utf-8")
        (out_dir / "index.html").chmod(0o644)

    verify_generated_site(out_dir, fingerprint, set(top_vcodes), newest_vcode, env)
    print(
        f"OK: Built & verified F-Droid repo at {out_dir}/fdroid/repo "
        f"(latest v{newest_vname} [{newest_vcode}], {len(top_vcodes)} APKs, fingerprint={fingerprint})"
    )


if __name__ == "__main__":
    main()
