from __future__ import annotations

import os
import secrets
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BUILD_SCRIPT = ROOT / "app" / "build.gradle.kts"
GITIGNORE = ROOT / ".gitignore"
BUILD_DOC = ROOT / "docs" / "BUILD.md"

RUN_GRADLE_TESTS = os.environ.get("KESTREL_RUN_SIGNING_GRADLE_TESTS", "").lower() in {
    "1",
    "true",
    "yes",
}

RELEASE_SIGNING_VARIABLES = (
    "KESTREL_RELEASE_STORE_FILE",
    "KESTREL_RELEASE_KEY_ALIAS",
    "KESTREL_RELEASE_KEY_PASSWORD",
    "KESTREL_RELEASE_STORE_PASSWORD",
)

INSPECT_SIGNING_INIT_SCRIPT = """
gradle.projectsEvaluated {
    def app = gradle.rootProject.findProject(':app')
    def android = app.extensions.getByName('android')
    def debugConfig = android.buildTypes.debug.signingConfig
    def releaseConfig = android.buildTypes.release.signingConfig
    def releaseSigning = android.signingConfigs.findByName('release')

    println "KESTREL_TEST_DEBUG_SIGNING=${debugConfig?.name ?: ''}"
    println "KESTREL_TEST_RELEASE_SIGNING=${releaseConfig?.name ?: ''}"
    println "KESTREL_TEST_RELEASE_STORE_PRESENT=${releaseSigning?.storeFile != null}"
    println "KESTREL_TEST_RELEASE_STORE_EXISTS=${releaseSigning?.storeFile?.exists() ?: false}"

    def expectedStore = System.getenv('KESTREL_TEST_EXPECTED_STORE')
    def storeMatches = expectedStore != null && releaseSigning?.storeFile != null &&
        releaseSigning.storeFile.canonicalFile == new File(expectedStore).canonicalFile
    println "KESTREL_TEST_STORE_MATCHES=${storeMatches}"

    def expectedAlias = System.getenv('KESTREL_TEST_EXPECTED_ALIAS')
    println "KESTREL_TEST_ALIAS_MATCHES=${expectedAlias != null && releaseSigning?.keyAlias == expectedAlias}"

    def expectedStorePassword = System.getenv('KESTREL_TEST_EXPECTED_STORE_PASSWORD')
    println "KESTREL_TEST_STORE_PASSWORD_MATCHES=${expectedStorePassword != null && releaseSigning?.storePassword == expectedStorePassword}"

    def expectedKeyPassword = System.getenv('KESTREL_TEST_EXPECTED_KEY_PASSWORD')
    println "KESTREL_TEST_KEY_PASSWORD_MATCHES=${expectedKeyPassword != null && releaseSigning?.keyPassword == expectedKeyPassword}"

    def defaultFields = android.defaultConfig.buildConfigFields
    println "KESTREL_TEST_UPDATE_CHANNEL_AUTHORIZED=${defaultFields['UPDATE_CHANNEL_AUTHORIZED']?.value}"
    def fullFlavor = android.productFlavors.findByName('full')
    println "KESTREL_TEST_FULL_IN_APP_UPDATES=${fullFlavor?.buildConfigFields?.get('FEATURE_IN_APP_UPDATES_ENABLED')?.value}"
}
"""


class SigningConfigurationContractTest(unittest.TestCase):
    def test_build_script_removes_upstream_signing_material_and_fallbacks(self) -> None:
        content = BUILD_SCRIPT.read_text(encoding="utf-8")
        self.assertNotIn("NUVIO_RELEASE_", content)
        self.assertNotIn("nuviotv.jks", content)
        self.assertNotRegex(content, r'(?i)(?:keyAlias|keyPassword|storePassword)\s*=\s*"[^"]+"')
        signing = content.split('fun secureSigningProperty', 1)[1].split('val kestrelReleaseSigningConfigured', 1)[0]
        self.assertNotIn('localProperties', signing)
        self.assertNotRegex(content, r'localProperties\.getProperty\(\s*"KESTREL_RELEASE_[A-Z_]+"\s*,')

    def test_gitignore_ignores_new_sensitive_artifacts(self) -> None:
        patterns = {
            line.strip()
            for line in GITIGNORE.read_text(encoding="utf-8").splitlines()
            if line.strip() and not line.lstrip().startswith("#")
        }
        required = {
            "*.jks",
            "*.keystore",
            "*.p12",
            "*.pfx",
            ".env",
            ".env.*",
            "*.apk",
            "*.aab",
            "*.apks",
            "*.xapk",
            "google-services.json",
            "*.perfetto-trace",
            ".idea/",
            ".kotlin/",
        }
        self.assertEqual(sorted(required - patterns), [])

    def test_build_documentation_documents_signing_contract_and_verification(self) -> None:
        self.assertTrue(BUILD_DOC.is_file(), "docs/BUILD.md is missing")
        content = BUILD_DOC.read_text(encoding="utf-8")
        for expected in (
            *RELEASE_SIGNING_VARIABLES,
            "CI_USE_DEBUG_SIGNING=true",
            "assembleFullDebug",
            "assembleFullRelease",
            "apksigner",
            "manifest",
        ):
            self.assertIn(expected, content)


@unittest.skipUnless(
    RUN_GRADLE_TESTS,
    "set KESTREL_RUN_SIGNING_GRADLE_TESTS=1 to run the Gradle signing configuration tests",
)
class SigningConfigurationGradleTest(unittest.TestCase):
    def setUp(self) -> None:
        for local_file in ("local.properties", "local.dev.properties"):
            if (ROOT / local_file).exists():
                self.skipTest(f"{local_file} present: signing tests require a clean worktree")

    def _run_gradle(self, task: str, extra_env: dict[str, str] | None = None) -> subprocess.CompletedProcess[str]:
        env = os.environ.copy()
        for key in list(env):
            if key == "CI_USE_DEBUG_SIGNING" or key.startswith(
                ("KESTREL_RELEASE_", "NUVIO_RELEASE_", "KESTREL_TEST_")
            ):
                env.pop(key, None)
        if extra_env:
            env.update(extra_env)

        with tempfile.TemporaryDirectory() as temp_dir:
            init_script = Path(temp_dir) / "inspect-signing.gradle"
            init_script.write_text(INSPECT_SIGNING_INIT_SCRIPT, encoding="utf-8")
            if os.name == "nt":
                command = ["cmd", "/c", str(ROOT / "gradlew.bat")]
            else:
                command = [str(ROOT / "gradlew")]
            command.extend([task, "--offline", "--no-configuration-cache", "--console=plain", "-I", str(init_script)])
            return subprocess.run(
                command,
                cwd=ROOT,
                env=env,
                text=True,
                capture_output=True,
                timeout=360,
                check=False,
            )

    @staticmethod
    def _output(result: subprocess.CompletedProcess[str]) -> str:
        return (result.stdout or "") + (result.stderr or "")

    @staticmethod
    def _markers(output: str) -> dict[str, str]:
        markers: dict[str, str] = {}
        for line in output.splitlines():
            if line.startswith("KESTREL_TEST_"):
                key, _, value = line.partition("=")
                markers[key] = value
        return markers

    def test_unconfigured_release_fails_at_signing_with_clear_missing_variables(self) -> None:
        result = self._run_gradle(":app:packageFullReleaseResources")
        output = self._output(result)
        markers = self._markers(output)

        self.assertNotEqual(result.returncode, 0, output)
        self.assertEqual(markers.get("KESTREL_TEST_DEBUG_SIGNING"), "debug", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_SIGNING"), "release", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_STORE_PRESENT"), "false", output)
        for variable in RELEASE_SIGNING_VARIABLES:
            self.assertIn(variable, output)
        self.assertIn("verifyKestrelReleaseSigning", output)
        self.assertNotIn("nuviotv.jks", output)

    def test_upstream_nuvio_variables_do_not_configure_kestrel_release(self) -> None:
        with tempfile.TemporaryDirectory() as temp_dir:
            upstream_file = Path(temp_dir) / "upstream-release.jks"
            upstream_file.write_bytes(b"not a real keystore")
            result = self._run_gradle(
                ":app:packageFullReleaseResources",
                {
                    "NUVIO_RELEASE_STORE_FILE": str(upstream_file),
                    "NUVIO_RELEASE_KEY_ALIAS": "androiddebugkey",
                    "NUVIO_RELEASE_KEY_PASSWORD": "synthetic-upstream-key-password",
                    "NUVIO_RELEASE_STORE_PASSWORD": "synthetic-upstream-store-password",
                },
            )
        output = self._output(result)
        markers = self._markers(output)

        self.assertNotEqual(result.returncode, 0, output)
        self.assertEqual(markers.get("KESTREL_TEST_DEBUG_SIGNING"), "debug", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_SIGNING"), "release", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_STORE_PRESENT"), "false", output)
        for variable in RELEASE_SIGNING_VARIABLES:
            self.assertIn(variable, output)

    def test_debug_signing_qa_uses_debug_key_and_keeps_updater_disabled(self) -> None:
        result = self._run_gradle(":app:help", {"CI_USE_DEBUG_SIGNING": "true"})
        output = self._output(result)
        markers = self._markers(output)

        self.assertEqual(result.returncode, 0, output)
        self.assertEqual(markers.get("KESTREL_TEST_DEBUG_SIGNING"), "debug", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_SIGNING"), "debug", output)
        self.assertEqual(markers.get("KESTREL_TEST_UPDATE_CHANNEL_AUTHORIZED"), "false", output)
        self.assertEqual(markers.get("KESTREL_TEST_FULL_IN_APP_UPDATES"), "false", output)

    def test_partial_kestrel_release_configuration_fails_at_signing(self) -> None:
        result = self._run_gradle(
            ":app:packageFullReleaseResources",
            {
                "KESTREL_RELEASE_KEY_ALIAS": "synthetic-release-alias",
                "KESTREL_RELEASE_KEY_PASSWORD": "synthetic-release-key-password",
                "KESTREL_RELEASE_STORE_PASSWORD": "synthetic-release-store-password",
            },
        )
        output = self._output(result)
        markers = self._markers(output)

        self.assertNotEqual(result.returncode, 0, output)
        self.assertEqual(markers.get("KESTREL_TEST_DEBUG_SIGNING"), "debug", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_SIGNING"), "release", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_STORE_PRESENT"), "false", output)
        self.assertIn("KESTREL_RELEASE_STORE_FILE", output)

    def test_complete_kestrel_release_configuration_validates_release(self) -> None:
        keytool = shutil.which("keytool")
        if keytool is None:
            self.skipTest("keytool not available to generate a synthetic test keystore")
        with tempfile.TemporaryDirectory() as temp_dir:
            keystore = Path(temp_dir) / "kestrel-synthetic.jks"
            alias = "kestrel-synthetic-test"
            synthetic_secret = " " + secrets.token_hex(16) + " "
            subprocess.run(
                [
                    keytool,
                    "-genkeypair",
                    "-storetype",
                    "PKCS12",
                    "-keystore",
                    str(keystore),
                    "-storepass",
                    synthetic_secret,
                    "-keypass",
                    synthetic_secret,
                    "-alias",
                    alias,
                    "-dname",
                    "CN=Kestrel Synthetic Test,O=Test,C=IT",
                    "-keyalg",
                    "RSA",
                    "-keysize",
                    "2048",
                    "-validity",
                    "2",
                    "-noprompt",
                ],
                text=True,
                capture_output=True,
                check=True,
                timeout=120,
            )
            result = self._run_gradle(
                ":app:validateSigningFullRelease",
                {
                    "KESTREL_RELEASE_STORE_FILE": str(keystore),
                    "KESTREL_RELEASE_KEY_ALIAS": alias,
                    "KESTREL_RELEASE_KEY_PASSWORD": synthetic_secret,
                    "KESTREL_RELEASE_STORE_PASSWORD": synthetic_secret,
                    "KESTREL_TEST_EXPECTED_STORE": str(keystore),
                    "KESTREL_TEST_EXPECTED_ALIAS": alias,
                    "KESTREL_TEST_EXPECTED_STORE_PASSWORD": synthetic_secret,
                    "KESTREL_TEST_EXPECTED_KEY_PASSWORD": synthetic_secret,
                },
            )
        output = self._output(result)
        markers = self._markers(output)

        self.assertEqual(result.returncode, 0, output)
        self.assertEqual(markers.get("KESTREL_TEST_DEBUG_SIGNING"), "debug", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_SIGNING"), "release", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_STORE_PRESENT"), "true", output)
        self.assertEqual(markers.get("KESTREL_TEST_RELEASE_STORE_EXISTS"), "true", output)
        self.assertEqual(markers.get("KESTREL_TEST_STORE_MATCHES"), "true", output)
        self.assertEqual(markers.get("KESTREL_TEST_ALIAS_MATCHES"), "true", output)
        self.assertEqual(markers.get("KESTREL_TEST_STORE_PASSWORD_MATCHES"), "true", output)
        self.assertEqual(markers.get("KESTREL_TEST_KEY_PASSWORD_MATCHES"), "true", output)


if __name__ == "__main__":
    unittest.main()
