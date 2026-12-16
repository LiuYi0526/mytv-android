#!/usr/bin/env python3
"""Compute CI beta version numbers and verify/package signed CI beta APKs."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import ssl
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[2]
sys.dont_write_bytecode = True
sys.path.insert(0, str(ROOT / 'scripts'))
from check_native_alignment import check_archive

MAX_CHANGELOG_COMMITS = 30
MAX_PATCH_CI_DISTANCE = 999


def run(command, cwd=None):
    result = subprocess.run(
        [str(x) for x in command],
        cwd=cwd,
        capture_output=True,
        text=True,
        encoding='utf8',
        errors='replace',
    )
    if result.returncode:
        raise RuntimeError(result.stdout + result.stderr)
    return result.stdout


def git(*args):
    return run(['git', '-c', 'safe.directory=' + ROOT.as_posix(), '-C', ROOT, *args])


def git_tag_exists(tag_name):
    result = subprocess.run(
        [
            'git',
            '-c',
            'safe.directory=' + ROOT.as_posix(),
            '-C',
            str(ROOT),
            'rev-parse',
            '-q',
            '--verify',
            f'refs/tags/{tag_name}',
        ],
        capture_output=True,
        text=True,
        encoding='utf8',
        errors='replace',
    )
    return result.returncode == 0


def read_base_version():
    version = dict(
        line.split('=', 1)
        for line in (ROOT / 'version.properties').read_text(encoding='utf8').splitlines()
        if '=' in line and not line.lstrip().startswith('#')
    )
    base_name = version['versionName'].strip()
    raw_code = int(version['versionCode'].strip())
    match = re.match(r'^(\d+)\.(\d+)\.(\d+)', base_name)
    if not match:
        raise ValueError(f'Invalid versionName in version.properties: {base_name}')
    major, minor, patch = (int(x) for x in match.groups())
    if minor >= 100 or patch >= 100:
        raise ValueError(f'minor/patch version out of versionCode encoding range (<100): {base_name}')
    return base_name, raw_code, major, minor, patch


def compute_stable_base_code(raw_code, major, minor, patch):
    encoded = major * 10_000_000 + minor * 100_000 + patch * 1_000
    return max(raw_code, encoded)


def compute_ci_metadata(event_name='push'):
    _, raw_code, major, minor, patch = read_base_version()
    base_core = f'{major}.{minor}.{patch}'
    candidate_tag = f'v{base_core}'
    has_base_tag = git_tag_exists(candidate_tag)
    if has_base_tag:
        distance = int(git('rev-list', '--count', f'{candidate_tag}..HEAD').strip())
        base_tag = candidate_tag
    else:
        distance = int(git('rev-list', '--count', 'HEAD').strip())
        base_tag = ''

    short_sha = git('rev-parse', '--short=7', 'HEAD').strip()
    skip = distance <= 0 and event_name != 'workflow_dispatch'
    effective_distance = max(distance, 1)
    if effective_distance > MAX_PATCH_CI_DISTANCE:
        raise ValueError(
            f'CI commit distance {effective_distance} exceeds {MAX_PATCH_CI_DISTANCE}; '
            'bump version.properties before building additional CI releases'
        )

    stable_base_code = compute_stable_base_code(raw_code, major, minor, patch)
    version_name = f'{major}.{minor}.{patch + 1}-ci.{effective_distance}.{short_sha}'
    version_code = stable_base_code + effective_distance
    return {
        'skip': skip,
        'version_name': version_name,
        'version_code': version_code,
        'base_tag': base_tag,
        'distance': distance,
        'effective_distance': effective_distance,
        'short_sha': short_sha,
    }


def is_housekeeping_subject(subject):
    return bool(re.match(r'^chore\(update\):\s*更新\s+\S+\s+稳定版更新清单\b', subject))


def collect_mainline_commits(rev_range):
    raw = git('log', '--first-parent', '--pretty=format:%H%x1f%P%x1f%s%x1f%b%x1e', rev_range)
    entries = []
    for record in raw.split('\x1e'):
        record = record.strip()
        if not record:
            continue
        parts = record.split('\x1f')
        if len(parts) < 3:
            continue
        sha = parts[0].strip()
        parents = parts[1].strip().split()
        subject = parts[2].strip()
        body = parts[3].strip() if len(parts) > 3 else ''
        if not sha or not subject or is_housekeeping_subject(subject):
            continue
        if len(parents) > 1 and subject.startswith('Merge '):
            body_title = next((line.strip() for line in body.splitlines() if line.strip()), '')
            if body_title and not is_housekeeping_subject(body_title):
                entries.append(f'{body_title} ({sha[:7]})')
                continue
            sub_lines = git('log', '--no-merges', '--pretty=format:%H%x1f%s', f'{parents[0]}..{parents[1]}').splitlines()
            for sub in sub_lines:
                if '\x1f' not in sub:
                    continue
                sub_sha, sub_subj = (x.strip() for x in sub.split('\x1f', 1))
                if sub_sha and sub_subj and not is_housekeeping_subject(sub_subj):
                    entries.append(f'{sub_subj} ({sub_sha[:7]})')
            continue
        entries.append(f'{subject} ({sha[:7]})')
    return entries


def build_release_notes(base_tag, short_sha, distance):
    rev_range = f'{base_tag}..HEAD' if base_tag else 'HEAD'
    commits = collect_mainline_commits(rev_range)
    if base_tag and distance > 0:
        count_label = f'{len(commits)} 项主线更新' if commits else f'{distance} 次提交'
        header = f'测试版自动构建（基于 {base_tag} 之后 {count_label}，源码 {short_sha}）'
    elif base_tag:
        header = f'测试版手动构建（基于 {base_tag}，源码 {short_sha}）'
    else:
        header = f'测试版自动构建（源码 {short_sha}）'

    if not commits:
        return header + '\n'

    shown = commits[:MAX_CHANGELOG_COMMITS]
    bullet_lines = [f'- {item}' for item in shown]
    if len(commits) > MAX_CHANGELOG_COMMITS:
        bullet_lines.append(f'- ……另有 {len(commits) - MAX_CHANGELOG_COMMITS} 项更早更新')
    return header + '\n\n' + '\n'.join(bullet_lines) + '\n'


def package_ci_release(build_tools, repository, release_tag, name, code, output_dir, base_tag=None):
    if not re.fullmatch(r'\d+\.\d+\.\d+-[A-Za-z0-9.-]+', name):
        raise ValueError(f'Invalid CI pre-release versionName: {name}')

    if base_tag is None:
        meta = compute_ci_metadata(event_name='workflow_dispatch')
        base_tag = meta['base_tag']
        distance = meta['distance']
    else:
        distance = int(git('rev-list', '--count', f'{base_tag}..HEAD').strip()) if base_tag else 0

    cert = ssl.PEM_cert_to_DER_cert((ROOT / 'docs/release-certificate.pem').read_text(encoding='utf8'))
    expected_digest = hashlib.sha256(cert).hexdigest()
    tools = build_tools.resolve()
    java_home = os.environ.get('JAVA_HOME')
    java = Path(java_home) / 'bin' / ('java.exe' if os.name == 'nt' else 'java') if java_home else 'java'
    aapt = tools / ('aapt.exe' if os.name == 'nt' else 'aapt')
    packages = {
        'armeabi-v7a': {'armeabi-v7a'},
        'arm64-v8a': {'arm64-v8a'},
        'universal': {'armeabi-v7a', 'arm64-v8a', 'x86', 'x86_64'},
    }
    source = ROOT / 'tv/build/outputs/apk/original/release'
    output_dir.mkdir(parents=True, exist_ok=True)

    sums, assets = [], []
    for abi, expected_abis in packages.items():
        filename = f'liuguang-tv-{name}-{abi}.apk'
        apk = source / filename
        if not apk.is_file():
            raise FileNotFoundError(apk)
        signature = run([java, '-jar', tools / 'lib/apksigner.jar', 'verify', '--verbose', '--print-certs', apk])
        digest = re.search(r'Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]+)', signature)
        if not digest or digest.group(1).lower() != expected_digest:
            raise ValueError('Unexpected APK signer: ' + filename)
        # Windows aapt does not reliably accept non-ASCII absolute paths in argv.
        badging = run([aapt, 'dump', 'badging', apk.name], cwd=apk.parent)
        pattern = (
            r"package: name='io.github.liuyi0526.mytv' versionCode='"
            + str(code)
            + r"' versionName='"
            + re.escape(name)
            + "'"
        )
        if not re.search(pattern, badging):
            raise ValueError('Unexpected package/version: ' + filename)
        if 'application-debuggable' in badging or "sdkVersion:'24'" not in badging:
            raise ValueError('Unexpected debug/minSdk configuration: ' + filename)
        with zipfile.ZipFile(apk) as archive:
            abis = {n.split('/')[1] for n in archive.namelist() if n.startswith('lib/') and n.endswith('.so')}
        if abis != expected_abis:
            raise ValueError(f'Unexpected ABIs in {filename}: {abis}')
        if abi != 'armeabi-v7a' and not check_archive(apk):
            raise ValueError('16 KB alignment failed: ' + filename)
        shutil.copy2(apk, output_dir / filename)
        sha256 = hashlib.sha256(apk.read_bytes()).hexdigest()
        sums.append(sha256 + '  ' + filename)
        assets.append({
            'name': filename,
            'browser_download_url': f'https://github.com/{repository}/releases/download/{release_tag}/{filename}',
            'sha256': sha256,
        })
        print('Verified:', filename)

    (output_dir / 'SHA256SUMS.txt').write_text('\n'.join(sums) + '\n', encoding='utf8')

    commit = git('rev-parse', 'HEAD').strip()
    short_sha = commit[:7]
    notes_text = build_release_notes(base_tag, short_sha, distance)
    (output_dir / 'RELEASE_NOTES.md').write_text(notes_text, encoding='utf8')

    manifest = {
        'tag_name': 'v' + name,
        'body': notes_text.strip(),
        'assets': assets,
    }
    (output_dir / 'beta.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf8')

    mapping = ROOT / 'tv/build/outputs/mapping/originalRelease/mapping.txt'
    if not mapping.is_file():
        raise FileNotFoundError('R8 mapping is missing')
    symbols = output_dir / 'debug-symbols'
    symbols.mkdir(exist_ok=True)
    shutil.copy2(mapping, symbols / 'mapping.txt')

    dirty = bool(git('status', '--porcelain').strip())
    info = {
        'applicationId': 'io.github.liuyi0526.mytv',
        'channel': 'beta',
        'releaseTag': release_tag,
        'versionName': name,
        'versionCode': code,
        'baseTag': base_tag,
        'commitDistance': distance,
        'certificateSha256': expected_digest,
        'sourceCommit': commit,
        'workingTreeDirty': dirty,
    }
    (output_dir / 'build-info.json').write_text(json.dumps(info, indent=2) + '\n', encoding='utf8')
    print('CI beta files:', output_dir)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument('--compute-version', action='store_true')
    mode.add_argument('--package', action='store_true')

    parser.add_argument('--event-name', default='push')
    parser.add_argument('--github-output', type=Path)

    parser.add_argument('--build-tools', type=Path)
    parser.add_argument('--repository', default='LiuYi0526/mytv-android')
    parser.add_argument('--release-tag', default='ci')
    parser.add_argument('--version-name')
    parser.add_argument('--version-code', type=int)
    parser.add_argument('--base-tag')
    parser.add_argument('--output', type=Path, default=ROOT / 'dist')
    args = parser.parse_args()

    if args.compute_version:
        meta = compute_ci_metadata(event_name=args.event_name)
        if args.github_output:
            with args.github_output.open('a', encoding='utf8') as out:
                out.write(f"skip={'true' if meta['skip'] else 'false'}\n")
                out.write(f"version_name={meta['version_name']}\n")
                out.write(f"version_code={meta['version_code']}\n")
                out.write(f"base_tag={meta['base_tag']}\n")
                out.write(f"distance={meta['distance']}\n")
                out.write(f"short_sha={meta['short_sha']}\n")
        print(json.dumps(meta, ensure_ascii=False, indent=2))
        return

    if not args.build_tools or not args.version_name or args.version_code is None:
        parser.error('--package requires --build-tools, --version-name, and --version-code')

    package_ci_release(
        build_tools=args.build_tools,
        repository=args.repository,
        release_tag=args.release_tag,
        name=args.version_name,
        code=args.version_code,
        output_dir=args.output,
        base_tag=args.base_tag,
    )


if __name__ == '__main__':
    main()
