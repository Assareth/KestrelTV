"""Create a new source snapshot from an explicitly reviewed local commit."""
import argparse
import hashlib
import io
import re
from pathlib import Path
from types import ModuleType

ROOT = Path(__file__).absolute().parent.parent
BASE = '939c4cdc331d08bf226bc78af30db5697d37845e'
KIT = {
    'tools/bootstrap.py': '7fbce264d551cba0a4cff16244fa7502c6e04b11d416cb565252c0dc820f7ec1',
    'docs/EXPORT.md': 'e7c4f589dc45af5cde0808f908b3b4381ce3fa589d99f486d1e19d9a2fed67b0',
    'tools/upstream.sha256': '5f3375f5bdc95a9566e5d52ec159b58798946e9d03af6a6b85120e1c352a0c38',
}
FILES = {
    'LICENSE', 'README.md', 'CONTRIBUTING.md', 'docs/UPSTREAM.md',
    'build.gradle.kts', 'settings.gradle.kts', 'compose_stability_config.conf',
    'gradle.properties', 'gradle/libs.versions.toml', 'gradle/wrapper/gradle-wrapper.properties',
    'gradlew', 'gradlew.bat', 'local.example.properties', 'scripts/tests/test_branding_assets.py',
    'scripts/tests/test_signing_config.py', 'app/src/main/res/raw/isrg_root_x2.pem',
    'app/src/main/res/raw/isrgrootx1.pem',
}
ROOTS = ('app/', 'baselineprofile/', 'ffmpeg-decoder-downmix/', 'DV7/', 'assets/', 'scripts/branding/')
SUFFIXES = ('.kt', '.java', '.xml', '.h', '.cpp', '.cc', '.sh', '.kts', '.pro', '.md',
            '.svg', '.png', '.txt', '.py')
IGNORE = b'''*.aar
*.jar
*.ttf
*.a
*.apk
*.aab
*.apks
*.jks
*.keystore
*.key
*.p12
*.pfx
*.log
.env*
local*.properties
!local.example.properties
.gradle/
.kotlin/
.idea/
.cxx/
__pycache__/
/build/
/*/build/
'''


def verified(name, path):
    data = path.read_bytes().replace(b'\r\n', b'\n')
    if hashlib.sha256(data).hexdigest() != KIT[name]:
        raise ValueError(f'unreviewed kit: {name}')
    return data


BOOTSTRAP = 'tools/bootstrap.py'
# Never resolve a module or cached bytecode by name. Export the same verified bytes.
bootstrap_bytes = verified(BOOTSTRAP, ROOT / BOOTSTRAP)
bootstrap = ModuleType('bootstrap')
bootstrap.__file__ = str(ROOT / BOOTSTRAP)
exec(compile(bootstrap_bytes, bootstrap.__file__, 'exec'), vars(bootstrap))


def selected(commit):
    result = {}
    for name, entry in bootstrap.tree(ROOT, commit).items():
        if name == 'libmpv-android' and entry[0] == '160000':
            continue
        if entry[0] not in ('100644', '100755'):
            raise ValueError('link or unsupported mode')
        if name in FILES or (name.startswith(ROOTS) and name.endswith(SUFFIXES)):
            bootstrap.safe_name(name)
            result[name] = entry
    if not FILES.issubset(result) or len({n.lower() for n in result}) != len(result):
        raise ValueError('incomplete or ambiguous input')
    return result


def sources(commit):
    entries = selected(commit)
    if entries != selected(BASE):
        raise ValueError('source changes require review')
    request = ''.join(oid + '\n' for _, oid in entries.values()).encode()
    stream = io.BytesIO(bootstrap.git(ROOT, 'cat-file', '--batch', data=request))
    output = {}
    replacements = 0
    for name, (_, oid) in entries.items():
        actual, kind, size = stream.readline().decode().split()
        data = stream.read(int(size))
        if actual != oid or kind != 'blob' or len(data) != int(size) or stream.read(1) != b'\n':
            raise ValueError('unexpected Git response')
        if name.endswith('/InAppYouTubeExtractor.kt'):
            data, count = re.subn(rb'(?m)^private const val FALLBACK_API_KEY = "AIza[\w-]{35}"$',
                                  b'private const val FALLBACK_API_KEY = ""', data)
            replacements += count
        if not name.endswith('.png'):
            data.decode('utf-8')
            if re.search(rb'\x00|AIza[\w-]{35}|-----BEGIN [A-Z ]*PRIVATE KEY-----', data):
                raise ValueError(f'unsafe content: {name}')
        output[name] = data
    if replacements != 1:
        raise ValueError('unexpected fallback declaration')
    for name in KIT:
        path = bootstrap.guard(ROOT / name)
        output[name] = bootstrap_bytes if name == BOOTSTRAP else verified(name, path)
    output['.gitignore'] = IGNORE
    return output


def snapshot(commit, destination):
    destination = bootstrap.guard(destination)
    if destination.exists():
        raise FileExistsError(destination)
    contents = sources(commit)
    destination.mkdir(mode=0o700)
    for name, data in contents.items():
        path = destination / name
        bootstrap.create(path, data)
        if name in ('gradlew', 'ffmpeg-decoder-downmix/src/main/jni/build_ffmpeg.sh'):
            path.chmod(0o755)
    print(f'{len(contents)} files exported from {commit}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('commit')
    parser.add_argument('destination', type=Path)
    args = parser.parse_args()
    snapshot(args.commit, args.destination)
