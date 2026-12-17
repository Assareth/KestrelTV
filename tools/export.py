"""Create a new source snapshot from an explicitly reviewed local commit."""
import argparse
import hashlib
import io
import re
from importlib.abc import InspectLoader
from importlib.util import module_from_spec, spec_from_file_location
from pathlib import Path

ROOT = Path(__file__).absolute().parent.parent
BASE = '939c4cdc331d08bf226bc78af30db5697d37845e'
KIT = {
    'tools/bootstrap.py': '7fbce264d551cba0a4cff16244fa7502c6e04b11d416cb565252c0dc820f7ec1',
    'docs/EXPORT.md': '93adbb1b5b8c574d78ed5747785bafa41c462bcabad65fb4002f785ff3f58895',
    'NOTICE.md': 'e247dbdd5f2d4972e71df5c064cbca56182125c9fa25cb58a4f2812ead733ec8',
    'licenses/Apache-2.0.txt': 'cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30',
    'licenses/DM-Sans-OFL.txt': '7ec15e79c59bc14b86436a17e5eb7926b46cbcaeb08e1a7e6c110b415e6eb2a2',
    'licenses/Open-Sans-OFL.txt': 'fbbbcfef55318de350562559b671360de6d597112ecc5c73881b05092db89602',
    'licenses/Just-Player.txt': '6b0382b16279f26ff69014300541967a356a666eb0b91b422f6862f6b7dad17e',
    'licenses/libdovi-MIT.txt': 'f35d4515dd8d81c7996af2b20e9605561d1af0c21bc12ba7cc4fa4c60aed2178',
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


class VerifiedBootstrapLoader(InspectLoader):
    def get_source(self, fullname):
        return bootstrap_bytes.decode('utf-8')

    def get_code(self, fullname):
        return self.source_to_code(bootstrap_bytes, str(ROOT / BOOTSTRAP))


loader = VerifiedBootstrapLoader()
spec = spec_from_file_location('bootstrap', ROOT / BOOTSTRAP, loader=loader)
if spec is None:
    raise ImportError('missing bootstrap spec')
bootstrap = module_from_spec(spec)
loader.exec_module(bootstrap)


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
