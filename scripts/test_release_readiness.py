from pathlib import Path
import unittest
import xml.etree.ElementTree as ET


PROJECT = Path(__file__).resolve().parents[1]
ANDROID = "{http://schemas.android.com/apk/res/android}"


class ReleasePrivacyTest(unittest.TestCase):
    def test_scoped_documents_do_not_require_storage_or_log_permissions(self):
        manifest = ET.parse(PROJECT / "app/src/main/AndroidManifest.xml")
        permissions = {node.get(ANDROID + "name") for node in manifest.findall("./uses-permission")}
        self.assertTrue({
            "android.permission.READ_LOGS",
            "android.permission.READ_MEDIA_DOCUMENTS",
            "android.permission.READ_EXTERNAL_STORAGE",
        }.isdisjoint(permissions))

    def test_android_backup_and_device_transfer_exclude_private_data(self):
        resources = PROJECT / "app/src/main/res/xml"
        domains = {
            "root", "file", "database", "sharedpref", "external",
            "device_root", "device_file", "device_database", "device_sharedpref",
        }
        legacy = ET.parse(resources / "backup_rules.xml").getroot()
        modern = ET.parse(resources / "data_extraction_rules.xml").getroot()

        for policy in (legacy, modern.find("cloud-backup"), modern.find("device-transfer")):
            with self.subTest(policy=policy.tag if policy is not None else "missing"):
                self.assertIsNotNone(policy)
                self.assertEqual(domains, {
                    rule.attrib["domain"] for rule in policy.findall("exclude")
                    if rule.get("path") == "."
                })

    def test_telemetry_has_no_implicit_startup_or_verification_ingestion_key(self):
        manifest = ET.parse(PROJECT / "app/src/main/AndroidManifest.xml")
        flags = {
            node.get(ANDROID + "name"): node.get(ANDROID + "value")
            for node in manifest.findall("./application/meta-data")
        }
        self.assertEqual("false", flags.get("io.sentry.auto-init"))
        self.assertEqual("false", flags.get("io.sentry.breadcrumbs.user-interaction"))

        build = (PROJECT / "app/build.gradle.kts").read_text()
        self.assertIn('if (verificationBuild) "" else providers.gradleProperty("BUGFENDER_API_KEY")', build)
