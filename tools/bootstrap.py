"""Offline, explicitly requested restoration of pinned build inputs."""
import argparse
import hashlib
import os
import re
import stat
import subprocess
from pathlib import Path

UPSTREAM = '4cb3e3492a1e17a911702e74926bedecd593edea'
MANIFEST = Path(__file__).absolute().with_name('upstream.sha256')
PIN = 'eabaef64a9e5e50a4b496c396893507eb251ee5956e2819a9c4103e4925a390f'


def guard(path):
    if path.drive.startswith('\\\\') or (os.name == 'nt' and any(
        ':' in part or part.endswith((' ', '.')) for part in path.parts if part != path.anchor
    )):
        raise ValueError('local canonical path required')
    if '..' in path.parts:
        raise ValueError('parent traversal')
    path = path.absolute()
    for item in [*reversed(path.parents), path]:
        try:
            info = item.lstat()
        except FileNotFoundError:
            continue
        if stat.S_ISLNK(info.st_mode) or getattr(info, 'st_file_attributes', 0) & stat.FILE_ATTRIBUTE_REPARSE_POINT:
            raise ValueError(f'link or reparse point: {item}')
        if not stat.S_ISDIR(info.st_mode) and not (
            item == path and stat.S_ISREG(info.st_mode) and info.st_nlink == 1
        ):
            raise ValueError(f'unsafe type: {item}')
    return path


def safe_name(name):
    for part in name.split('/'):
        if (not re.fullmatch(r'[A-Za-z0-9_][A-Za-z0-9_.+-]*', part) or part.endswith('.')
                or re.fullmatch(r'CON|PRN|AUX|NUL|COM\d|LPT\d', part.split('.')[0], re.I)):
            raise ValueError('unsafe tree path')


def git(repo, *args, data=None):
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith('GIT_')}
    env.update(GIT_CEILING_DIRECTORIES=str(guard(repo).parent),
               GIT_NO_LAZY_FETCH='1', GIT_ALLOW_PROTOCOL='', GIT_NO_REPLACE_OBJECTS='1')
    return subprocess.run(['git', '-C', str(repo.absolute()), *args], env=env, input=data,
                          stdout=subprocess.PIPE, check=True).stdout


def tree(repo, commit):
    if not re.fullmatch('[a-f0-9]{40}', commit) or git(repo, 'cat-file', '-t', commit) != b'commit\n':
        raise ValueError('full local commit required')
    entries = {}
    for line in git(repo, 'ls-tree', '-rz', commit).split(b'\0')[:-1]:
        meta, name = line.decode().split('\t', 1)
        mode, _, oid = meta.split()
        if name in entries:
            raise ValueError('duplicate tree entry')
        entries[name] = mode, oid
    return entries


def dependencies(data):
    data = data.replace(b'\r\n', b'\n')
    if hashlib.sha256(data).hexdigest() != PIN:
        raise ValueError('untrusted manifest')
    result = {}
    for line in data.decode('ascii').splitlines():
        digest, size, name = line.split()
        safe_name(name)
        result[name] = int(size), digest
    return result


def verify(data, size, digest):
    if len(data) != size or hashlib.sha256(data).hexdigest() != digest:
        raise ValueError('size or SHA-256 mismatch')


def create(path, data):
    guard(path).parent.mkdir(parents=True, exist_ok=True)
    with guard(path).open('xb') as output:
        output.write(data)


def bootstrap(root, repo=None):
    expected = dependencies(guard(MANIFEST).read_bytes())
    libs = guard(root / 'app/libs')
    allowed = {root / name for name in expected} | {libs / 'README.md'}
    if any(guard(item) not in allowed or not item.is_file() for item in libs.iterdir()):
        raise ValueError('unexpected app/libs entry')
    paths = {name: guard(root / name) for name in expected}
    if repo is None:
        for name, path in paths.items():
            verify(path.read_bytes(), *expected[name])
        return len(paths)
    if any(path.exists() for path in paths.values()):
        raise FileExistsError('refusing existing dependencies')
    entries = tree(repo, UPSTREAM)
    pending = {}
    for name, path in paths.items():
        mode, oid = entries[name]
        if mode != '100644':
            raise ValueError('not a regular upstream blob')
        data = git(repo, 'cat-file', 'blob', oid)
        verify(data, *expected[name])
        pending[path] = data
    for path, data in pending.items():
        create(path, data)
    return len(pending)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument('--check', action='store_true')
    action.add_argument('--apply', action='store_true')
    parser.add_argument('--repo', type=Path)
    args = parser.parse_args()
    if args.apply != bool(args.repo):
        parser.error('use --check or --apply --repo LOCAL_REPOSITORY')
    count = bootstrap(guard(MANIFEST).parent.parent, args.repo)
    print(f'{count} dependencies verified')


if __name__ == '__main__':
    main()
