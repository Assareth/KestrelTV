from __future__ import annotations

import hashlib
import os
import re
import secrets
import shutil
import subprocess
import tempfile
import unittest
import zipfile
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
gradle.beforeProject { p ->
    if (p.path == ":app") p.layout.buildDirectory.set(new File(System.getenv("KESTREL_TEST_BUILD")))
}
gradle.projectsEvaluated {
    def app = gradle.rootProject.findProject(':app')
    def android = app.extensions.getByName('android')
    println "KESTREL_TEST_UPLOAD=${app.extensions.getByName('sentry').autoUploadProguardMapping.get()}"
    for (flavor in ['Full', 'Playstore']) {
        def upload = app.tasks.getByName("uploadSentryProguardMappings${flavor}Release")
        println "KESTREL_TEST_UPLOAD_${flavor}=${upload.enabled}"
    }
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
    def play = android.productFlavors.findByName("playstore")
    println "KESTREL_TEST_PLAYSTORE_IN_APP_UPDATES=${play.buildConfigFields.get('FEATURE_IN_APP_UPDATES_ENABLED')?.value}"
}
"""


class SigningConfigurationContractTest(unittest.TestCase):
    def test_build_script_removes_upstream_signing_material_and_fallbacks(self) -> None:
        content = BUILD_SCRIPT.read_text(encoding="utf-8")
        self.assertFalse("NUVIO_RELEASE_" in content, "unsafe signing fallback")
        self.assertFalse("nuviotv.jks" in content, "unsafe signing fallback")
        self.assertFalse(bool(re.search(r'(?i)(?:keyAlias|keyPassword|storePassword)\s*=\s*"[^"]+"', content)), "unsafe signing assignment")
        signing = content.split('fun secureSigningProperty', 1)[1].split('val kestrelReleaseSigningConfigured', 1)[0]
        self.assertFalse('localProperties' in signing, "unsafe signing fallback")
        self.assertFalse(bool(re.search(r'localProperties\.getProperty\(\s*"KESTREL_RELEASE_[A-Z_]+"\s*,', content)), "unsafe signing assignment")

    def test_gradle_diagnostics_redact_untrusted_values(self) -> None:
        output = 'KESTREL_TEST_UPLOAD=synthetic-secret\n> Task :synthetic-secret FAILED'
        markers = SigningConfigurationGradleTest._markers(output)
        self.assertEqual(markers.get('KESTREL_TEST_UPLOAD'), 'redacted')
        self.assertFalse('synthetic-secret' in SigningConfigurationGradleTest._failure_summary(output))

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
            self.assertTrue(expected in content, expected)


@unittest.skipUnless(
    RUN_GRADLE_TESTS,
    "set KESTREL_RUN_SIGNING_GRADLE_TESTS=1 to run the Gradle signing configuration tests",
)
class SigningConfigurationGradleTest(unittest.TestCase):
    def setUp(self) -> None:
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.build = Path(temp.name) / "build"
        for local_file in ("local.properties", "local.dev.properties"):
            if (ROOT / local_file).exists():
                self.skipTest(f"{local_file} present: signing tests require a clean worktree")

    def _run_gradle(self, task: str, extra_env: dict[str, str] | None = None) -> subprocess.CompletedProcess[str]:
        env = os.environ.copy()
        for key in list(env):
            if key == "CI_USE_DEBUG_SIGNING" or key.startswith(
                ("SENTRY_", "KESTREL_SENTRY_", "KESTREL_RELEASE_", "NUVIO_RELEASE_", "KESTREL_TEST_")
            ):
                env.pop(key, None)
        env["KESTREL_TEST_BUILD"] = str(self.build)
        if extra_env:
            env.update(extra_env)

        with tempfile.TemporaryDirectory() as temp_dir:
            init_script = Path(temp_dir) / "inspect-signing.gradle"
            init_script.write_text(INSPECT_SIGNING_INIT_SCRIPT, encoding="utf-8")
            if os.name == "nt":
                command = ["cmd", "/c", str(ROOT / "gradlew.bat")]
            else:
                command = [str(ROOT / "gradlew")]
            command.extend([*task.split(), "--offline", "--no-configuration-cache", "--console=plain", "-I", str(init_script)])
            return subprocess.run(
                command,
                cwd=ROOT,
                env=env,
                text=True,
                errors="replace",
                capture_output=True,
                timeout=1800,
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
                markers[key] = value if value in {"true", "false", "release", "debug"} else "redacted"
        return markers

    @staticmethod
    def _failure_summary(output: str) -> str:
        if ':app:verifyKestrelReleaseSigning FAILED' in output:
            return 'release signing guard failed'
        return 'release build failed (Gradle output redacted)'

    def test_non_signing_release_tasks(self) -> None:
        tasks = [f":app:{prefix}{flavor}Release{suffix}" for flavor in ("Full", "Playstore")
                 for prefix, suffix in (("package", "Resources"), ("bundle", "Resources"),
                                        ("write", "SigningConfigVersions"))]
        result = self._run_gradle(" ".join(tasks))
        self.assertEqual(result.returncode, 0, "non-signing tasks failed")
        self.assertFalse("verifyKestrelReleaseSigning" in self._output(result))

    def test_sentry_upload_requires_consent_and_never_qa(self) -> None:
        credentials = {"SENTRY_" + name: "synthetic" for name in ("ORG", "PROJECT", "AUTH_TOKEN")}
        for consent, qa, expected in ((None, "false", "false"), ("false", "false", "false"),
                                      ("true", "true", "false"), ("true", "false", "true")):
            with self.subTest(consent=consent, qa=qa):
                env = dict(credentials, CI_USE_DEBUG_SIGNING=qa)
                if consent is not None:
                    env["KESTREL_SENTRY_UPLOAD"] = consent
                result = self._run_gradle(":app:help", env)
                self.assertEqual(result.returncode, 0)
                markers = self._markers(self._output(result))
                for suffix in ("", "_Full", "_Playstore"):
                    self.assertEqual(markers.get("KESTREL_TEST_UPLOAD" + suffix), expected)

    def _synthetic_signer(self) -> tuple[dict[str, str], bytes]:
        keytool = shutil.which("keytool")
        if not keytool:
            self.fail("keytool required")
        keystore = self.build.parent / "synthetic.p12"
        alias = "synthetic"
        password = " " + secrets.token_hex(16) + " "
        env: dict[str, str] = dict(zip(RELEASE_SIGNING_VARIABLES, (str(keystore), alias, password, password), strict=True))
        for name, value in zip(("STORE", "ALIAS", "KEY_PASSWORD", "STORE_PASSWORD"), tuple(env.values()), strict=True):
            env["KESTREL_TEST_EXPECTED_" + name] = value
        result = subprocess.run([
            keytool, "-genkeypair", "-storetype", "PKCS12", "-keystore", str(keystore),
            "-storepass:env", "TEMP_PASS", "-alias", alias, "-dname", "CN=Synthetic",
            "-keyalg", "RSA", "-validity", "2", "-noprompt",
        ], env=dict(os.environ, TEMP_PASS=password), capture_output=True, timeout=120)
        self.assertEqual(result.returncode, 0, "synthetic key generation failed")
        cert = subprocess.run([keytool, "-exportcert", "-keystore", str(keystore),
                               "-storepass:env", "TEMP_PASS", "-alias", alias],
                              env=dict(os.environ, TEMP_PASS=password), capture_output=True, timeout=120)
        self.assertEqual(cert.returncode, 0)
        return env, cert.stdout

    def test_aab_rejects_unsigned_payload_after_signing(self) -> None:
        env, certificate = self._synthetic_signer()
        bundle = self.build.parent / "synthetic.aab"
        with zipfile.ZipFile(bundle, "w") as archive:
            archive.writestr("base/assets/signed.txt", b"signed")
        result = subprocess.run([
            "jarsigner", "-keystore", env["KESTREL_RELEASE_STORE_FILE"],
            "-storepass:env", "TEMP_PASS", str(bundle), env["KESTREL_RELEASE_KEY_ALIAS"],
        ], env=dict(os.environ, TEMP_PASS=env["KESTREL_RELEASE_STORE_PASSWORD"]),
            capture_output=True, timeout=120)
        self.assertEqual(result.returncode, 0, "synthetic bundle signing failed")
        self._verify_certificate(bundle, certificate, env)
        with zipfile.ZipFile(bundle, "a") as archive:
            archive.writestr("base/assets/unsigned.txt", b"unsigned")
        with self.assertRaisesRegex(AssertionError, "bundle signature verification failed"):
            self._verify_certificate(bundle, certificate, env)

    def test_synthetic_release_artifacts(self) -> None:
        env, certificate = self._synthetic_signer()
        for kind, task in (("apk", "package"), ("aab", "bundle")):
            for flavor in ("Full", "Playstore"):
                with self.subTest(kind=kind, flavor=flavor):
                    result = self._run_gradle(f":app:{task}{flavor}Release", env)
                    output = self._output(result)
                    self.assertEqual(result.returncode, 0, self._failure_summary(output))
                    markers = self._markers(output)
                    self.assertEqual(markers.get("KESTREL_TEST_RELEASE_SIGNING"), "release")
                    for field in ("STORE", "ALIAS", "KEY_PASSWORD", "STORE_PASSWORD"):
                        self.assertEqual(markers.get(f"KESTREL_TEST_{field}_MATCHES"), "true")
                    directory = self.build / "outputs"
                    directory /= f"apk/{flavor.lower()}/release" if kind == "apk" else f"bundle/{flavor.lower()}Release"
                    artifacts = list(directory.glob("*." + kind))
                    self.assertTrue(bool(artifacts), "missing release output")
                    for artifact in artifacts:
                        self._verify_certificate(artifact, certificate, env)

    def _verify_certificate(self, artifact: Path, certificate: bytes, env: dict[str, str]) -> None:
        digest = hashlib.sha256(certificate).hexdigest()
        if artifact.suffix == ".apk":
            jars = Path(os.environ["ANDROID_HOME"]).glob("build-tools/*/lib/apksigner.jar")
            command = ["java", "-jar", str(max(jars)), "verify", "--print-certs", str(artifact)]
        else:
            # Strict verification rejects unsigned entries and entries not signed by this alias.
            verified = subprocess.run([
                "jarsigner", "-verify", "-strict", "-keystore", env["KESTREL_RELEASE_STORE_FILE"],
                "-storepass:env", "TEMP_PASS", str(artifact), env["KESTREL_RELEASE_KEY_ALIAS"],
            ], env=dict(os.environ, TEMP_PASS=env["KESTREL_RELEASE_STORE_PASSWORD"]),
                capture_output=True, timeout=120)
            self.assertEqual(verified.returncode, 0, "bundle signature verification failed")
            return
        result = subprocess.run(command, capture_output=True, timeout=120)
        self.assertEqual(result.returncode, 0, "signature verification failed")
        self.assertTrue(digest.encode() in result.stdout.lower().replace(b":", b""), "wrong signer")

    def test_release_artifact_guards(self) -> None:
        for flavor in ("Full", "Playstore"):
            for pattern in ("package{}", "package{}Bundle", "package{}UniversalApk", "sign{}Bundle", "bundle{}"):
                task = ":app:" + pattern.format(flavor + "Release")
                with self.subTest(task=task):
                    result = self._run_gradle(task + " --dry-run")
                    self.assertEqual(result.returncode, 0)
                    self.assertTrue(":app:verifyKestrelReleaseSigning SKIPPED" in self._output(result))

    def test_missing_upstream_partial_and_invalid_signing(self) -> None:
        upstream = {name.replace("KESTREL", "NUVIO"): "synthetic" for name in RELEASE_SIGNING_VARIABLES}
        partial: dict[str, str] = dict.fromkeys(RELEASE_SIGNING_VARIABLES[1:], "synthetic")
        invalid = dict(partial, KESTREL_RELEASE_STORE_FILE=str(self.build.parent), KESTREL_RELEASE_KEY_ALIAS="   ")
        for env, missing in (({}, RELEASE_SIGNING_VARIABLES), (upstream, RELEASE_SIGNING_VARIABLES),
                             (partial, RELEASE_SIGNING_VARIABLES[:1]), (invalid, RELEASE_SIGNING_VARIABLES[:2])):
            with self.subTest(case=len(env), missing=len(missing)):
                result = self._run_gradle(
                    ":app:verifyKestrelReleaseSigning :app:packageFullRelease :app:bundlePlaystoreRelease", env
                )
                output = self._output(result)
                markers = self._markers(output)
                self.assertNotEqual(result.returncode, 0)
                self.assertTrue(":app:verifyKestrelReleaseSigning FAILED" in output)
                self.assertEqual(markers.get("KESTREL_TEST_DEBUG_SIGNING"), "debug")
                self.assertEqual(markers.get("KESTREL_TEST_RELEASE_SIGNING"), "release")
                self.assertEqual(markers.get("KESTREL_TEST_RELEASE_STORE_PRESENT"), "false")
                for name in missing:
                    self.assertTrue(name in output, name)
                if env is invalid:
                    self.assertTrue("not a readable regular file" in output)

    def test_explicit_qa_signing(self) -> None:
        result = self._run_gradle(":app:verifyKestrelReleaseSigning", {"CI_USE_DEBUG_SIGNING": "true"})
        self.assertEqual(result.returncode, 0)
        markers = self._markers(self._output(result))
        for field in ("DEBUG_SIGNING", "RELEASE_SIGNING"):
            self.assertEqual(markers.get("KESTREL_TEST_" + field), "debug")
        for field in ("UPDATE_CHANNEL_AUTHORIZED", "FULL_IN_APP_UPDATES", "PLAYSTORE_IN_APP_UPDATES"):
            self.assertEqual(markers.get("KESTREL_TEST_" + field), "false")


if __name__ == "__main__":
    unittest.main()
