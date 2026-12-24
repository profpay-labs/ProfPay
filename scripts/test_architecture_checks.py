import unittest

from check_gradle_architecture import REQUIRED_APP_CLASSPATHS, violations
from check_presentation_imports import source_violations
from pathlib import Path


def configure(project_edges=(), missing=()):
    return {
        "projects": [
            {
                "path": origin,
                "dependencies": [{"project": target, "configuration": scope}],
            }
            for origin, target, scope in project_edges
        ],
        "classpaths": [
            {
                "project": ":app",
                "configuration": name,
                "missing": list(missing) if name == "stagingRuntimeClasspath" else [],
            }
            for name in sorted(REQUIRED_APP_CLASSPATHS)
        ],
    }


class GradleBoundaryTest(unittest.TestCase):
    def test_allowed_test_and_processor_edges(self):
        model = configure([
            (":feature:wallet", ":data:wallet", "androidTestImplementation"),
            (":feature:wallet", ":feature:settings", "testImplementation"),
            (":feature:wallet", ":data:wallet", "kspDebug"),
            (":core:security", ":domain:user", "api"),
        ])
        self.assertEqual([], violations(model))

    def test_backup_public_contract_requires_an_explicit_domain_export(self):
        for scope in ("implementation", "testImplementation"):
            with self.subTest(scope=scope):
                model = configure([(":core:security", ":domain:user", scope)])
                self.assertIn(":core:security must export :domain:user with api", violations(model))

    def test_release_feature_to_data_and_domain_to_core_are_rejected(self):
        model = configure([
            (":feature:wallet", ":data:wallet", "releaseImplementation"),
            (":domain:wallet", ":core:tron", "api"),
        ])
        self.assertEqual(2, sum("Forbidden production edge" in item for item in violations(model)))

    def test_cycle_is_rejected(self):
        model = configure([
            (":domain:user", ":domain:wallet", "implementation"),
            (":domain:wallet", ":domain:user", "api"),
        ])
        self.assertTrue(any("Production cycle" in item for item in violations(model)))

    def test_release_runtime_requires_okhttp_without_netty_grpc_providers(self):
        model = configure()
        release = next(item for item in model["classpaths"] if item["configuration"] == "releaseRuntimeClasspath")
        release["externals"] = ["io.grpc:grpc-okhttp:1.86.0"]
        self.assertEqual([], violations(model))

        release["externals"].append("io.grpc:grpc-netty-shaded:1.86.0")
        self.assertIn(":app releaseRuntimeClasspath: OkHttp must be the only gRPC transport", violations(model))

    def test_unresolved_dependency_and_missing_variant_are_reported(self):
        model = configure(missing=[{"requested": ":core:network", "from": ":app", "failure": "No matching variant"}])
        model["classpaths"] = [
            result for result in model["classpaths"] if result["configuration"] != "stagingCompileClasspath"
        ]
        self.assertTrue(any("stagingRuntimeClasspath: :core:network" in item for item in violations(model)))
        self.assertTrue(any("stagingCompileClasspath:" in item for item in violations(model)))

    def test_rpc_import_and_qualified_call_outside_presentation_are_rejected(self):
        source = """
          import com.profpay.core.tron.api.TronAddressApi as Activation
          val reader = com.profpay.core.tron.Tron
          // import com.profpay.core.tron.network.TronNodeManager
        """
        _, errors = source_violations(Path("feature/wallet/src/main/java/screen/WalletScreen.kt"), source)
        self.assertEqual(2, len(errors))
