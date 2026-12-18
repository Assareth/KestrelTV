import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import export

release = export.bootstrap


class ExportTest(unittest.TestCase):
    def test_reject_bootstrap_before_execution(self):
        with tempfile.TemporaryDirectory() as tmp:
            tools = Path(tmp) / 'tools'
            tools.mkdir()
            shutil.copy(export.__file__, tools)
            (tools / 'bootstrap.py').write_text("open('executed', 'w').close()")
            result = subprocess.run([sys.executable, '-I', 'tools/export.py', '--help'],
                                    cwd=tmp, capture_output=True)
            self.assertFalse((Path(tmp) / 'executed').exists())
            self.assertNotEqual(result.returncode, 0)
            self.assertIn(b'unreviewed kit', result.stderr)

    @unittest.skipUnless(os.getenv('NUVIO_PUBLIC_CLONE'), 'requires independent public clone')
    def test_exported_cli_public_clone(self):
        repo = Path(os.environ['NUVIO_PUBLIC_CLONE']).resolve()
        self.assertNotEqual(repo, export.ROOT.resolve())
        self.assertTrue((repo / '.git').is_dir())
        self.assertFalse((repo / '.git/objects/info/alternates').exists())
        self.assertEqual(release.git(repo, 'remote', 'get-url', 'origin').strip(),
                         b'https://github.com/NuvioMedia/NuvioTV.git')
        for ref in ('HEAD', 'refs/tags/1.1.1^{commit}'):
            self.assertEqual(release.git(repo, 'rev-parse', ref).strip(),
                             b'4cb3e3492a1e17a911702e74926bedecd593edea')
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp) / 'snapshot'
            export.snapshot(export.BASE, root)
            for args in (['--apply', '--repo', repo], ['--check']):
                result = subprocess.run([sys.executable, '-I', 'tools/bootstrap.py', *args],
                                        cwd=root, check=True, capture_output=True)
                count = len(release.dependencies(release.MANIFEST.read_bytes()))
                self.assertEqual(result.stdout.strip(), f'{count} dependencies verified'.encode())

    def test_upstream_boundary(self):
        base = release.tree(export.ROOT, export.BASE)
        upstream = release.tree(export.ROOT, release.UPSTREAM)
        managed = release.dependencies(release.MANIFEST.read_bytes())
        for name in managed:
            self.assertEqual(base[name], upstream[name], name)
            self.assertEqual(base[name][0], '100644')
        public = export.selected(export.BASE)
        self.assertFalse(public.keys() & managed.keys())
        for name, entry in base.items():
            if (name.endswith(('.png', '.svg', '.pem', '/trakt_logo_wordmark.xml',
                               '/BlurTransformation.kt', '/CustomDefaultTrackNameProvider.kt',
                               '/ffmpeg_jni.cc')) or '/mipmap-anydpi-v26/' in name or
                    (name.endswith('.java') and ('/dvmkv/' in name or name.startswith('ffmpeg-decoder-downmix/')))):
                self.assertIn(name, managed if entry == upstream.get(name) else public)
        self.assertEqual(sum(name.endswith('.png') for name in public), 90)

    def test_changed_managed_input_rejected(self):
        from unittest.mock import patch
        tree = release.tree(export.ROOT, export.BASE)
        upstream = release.tree(export.ROOT, release.UPSTREAM)
        tree['app/src/main/res/raw/jellyfin_logo.png'] = ('100644', '0' * 40)
        with patch.object(release, 'tree', side_effect=[tree, upstream]), self.assertRaises(ValueError):
            export.selected(export.BASE)

    def test_notice_pins_reject_tampering(self):
        with tempfile.TemporaryDirectory() as tmp:
            bad = Path(tmp) / 'changed'
            bad.write_bytes(b'changed')
            for name in ('NOTICE.md', 'licenses/Apache-2.0.txt', 'licenses/DM-Sans-OFL.txt',
                         'licenses/Open-Sans-OFL.txt', 'licenses/libdovi-MIT.txt',
                         'licenses/Just-Player.txt'):
                with self.subTest(name=name):
                    self.assertIn(name, export.KIT)
                    with self.assertRaises(ValueError):
                        export.verified(name, bad)

    def test_bad_paths(self):
        for path in ('../escape', 'a//b', '/absolute', 'a\\b', 'C:foo', 'a/CON.txt', '.git/config', 'a.', 'a/b ', 'a/./b'):
            with self.subTest(path=path), self.assertRaises(ValueError):
                release.safe_name(path)

    def test_new_directory_only(self):
        with tempfile.TemporaryDirectory(dir='.') as tmp, self.assertRaises(FileExistsError):
            export.snapshot(export.BASE, Path(tmp))

    def test_commit_not_ref(self):
        with self.assertRaises(ValueError):
            release.tree(Path.cwd(), 'HEAD')

    def test_no_implicit_parent_repo(self):
        with tempfile.TemporaryDirectory(dir='.') as tmp, self.assertRaises(subprocess.CalledProcessError):
            release.tree(Path(tmp), export.BASE)

    def test_manifest_tamper(self):
        for change in (b'', b'../bad', release.MANIFEST.read_bytes() + b'\n'):
            with self.assertRaises(ValueError):
                release.dependencies(change)

    def test_no_link_parents(self):
        with tempfile.TemporaryDirectory(dir='.') as tmp:
            link = Path(tmp) / 'link'
            try:
                link.symlink_to(Path(tmp).absolute(), target_is_directory=True)
            except OSError:
                self.skipTest('symlinks unavailable')
            with self.assertRaises(ValueError):
                release.guard(link / 'file')

    def test_snapshot_and_offline_bootstrap(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp).absolute() / 'snapshot'
            export.snapshot(export.BASE, root)
            for name, digest in export.KIT.items():
                self.assertEqual(hashlib.sha256((root / name).read_bytes()).hexdigest(), digest)
            names = {path.relative_to(root).as_posix() for path in root.rglob('*')}
            self.assertTrue({'LICENSE', 'ffmpeg-decoder-downmix/NOTICE.md',
                             'scripts/branding/licenses/Inter-OFL.txt'} <= names)
            self.assertFalse(names & {'.git', '.github', '.idea', '.kotlin', 'libmpv-android',
                                      'ACCESSIBILITY_HANDOVER.md'})
            forbidden = ('.log', '.p12', '.jks', '.apk', '.jar', '.aar', '.a', '.class', '.ttf')
            self.assertFalse(any(name.endswith(forbidden) for name in names))
            managed = release.dependencies(release.MANIFEST.read_bytes())
            self.assertFalse(names & managed.keys())
            subprocess.run([sys.executable, '-I', 'scripts/tests/test_signing_config.py',
                            'SigningConfigurationContractTest'], cwd=root, check=True)
            pem = root / 'app/src/main/res/raw/isrgrootx1.pem'
            pem.parent.mkdir(parents=True, exist_ok=True)
            pem.touch()
            with self.assertRaises(FileExistsError):
                release.bootstrap(root, export.ROOT)
            pem.unlink()
            extractor = next(root.rglob('InAppYouTubeExtractor.kt'))
            self.assertIn(b'private const val FALLBACK_API_KEY = ""', extractor.read_bytes())
            with self.assertRaises(FileNotFoundError):
                release.bootstrap(root)
            extra = root / 'app/libs/unexpected.aar'
            extra.touch()
            with self.assertRaises(ValueError):
                release.bootstrap(root, export.ROOT)
            extra.unlink()
            release.bootstrap(root, export.ROOT)
            release.bootstrap(root)
            with self.assertRaises(FileExistsError):
                release.bootstrap(root, export.ROOT)
            for item in (pem, next((root / 'app/libs').glob('*.aar'))):
                original = item.read_bytes()
                item.write_bytes(b'changed')
                with self.assertRaises(ValueError):
                    release.bootstrap(root)
                item.write_bytes(original)

    def test_corruption(self):
        with self.assertRaises(ValueError):
            release.verify(b'wrong', 5, '0' * 64)


if __name__ == '__main__':
    unittest.main()
