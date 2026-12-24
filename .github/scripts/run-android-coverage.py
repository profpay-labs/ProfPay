"""Run the wallet coverage suite on an already booted CI emulator."""

import json
import os
import re
import subprocess
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
RUNNER = "androidx.test.runner.AndroidJUnitRunner"

SUITES = [
    (
        "app", "com.profpay.wallet.debug", "com.profpay.wallet.debug.test",
        [
            ("presentation.ui.screens.createOrRecoveryWallet.RecoverWalletScreenTest",
             "selectingASuggestionMovesToTheNextCellInBothThemes"),
            ("presentation.ui.screens.createOrRecoveryWallet.RecoverWalletScreenTest",
             "pagingChangesOnlySuggestionsAndPhysicalKeysEditTheActiveWord"),
            ("presentation.ui.feature.wallet.send.SendFormTest", "copyClearAndPasteKeepTheWholeRecipient"),
            ("presentation.ui.components.custom.SwipeToConfirmTest", "transferHintPausesOnPressAndResumesOnRelease"),
            ("presentation.ui.screens.SplashScreenTest", "lightPrismStaysVisibleWhenNavigationStarts"),
            ("presentation.ui.screens.settings.EmergencyContentTest", "armedModeWarnsAndSeparatesDisarmFromDisable"),
            ("recovery.PinStorageTest", "legacyPinSurvivesThrottlingAndStorageErrorsAreNotWrongPins"),
        ],
    ),
    (
        "core/database", "com.profpay.core.database.test", "com.profpay.core.database.test",
        [
            ("IncomingTransferTest", "historyBeforePushStillAllowsOnlyOneAction"),
            ("PendingAmlTransactionTest", "lostResponseBlocksAnotherPaymentAfterTheOldTimeoutAndDatabaseReopen"),
        ],
    ),
    (
        "core/security", "com.profpay.core.security.test", "com.profpay.core.security.test",
        [("AccessStorageCompatibilityTest", "legacyPinsAndAttemptCounterAreSharedWithTheHiddenProcess")],
    ),
    (
        "data/transfer", "com.profpay.data.transfer.test", "com.profpay.data.transfer.test",
        [
            ("service.ConfirmedTransferSourcesTest", "everyOrderAndReplayKeepsTheFirstIdAndQueuesAmlOnlyOnce"),
            ("service.ConfirmedTransferSourcesTest", "invalidWalletApiPagePreservesHistoryAndCursorUntilCorrected"),
            ("service.TransferRecoveryRoomTest", "reservationsIncludeTheFeeAndRejectASecondDebitOverBalance"),
            ("service.SotActivationRoomTest", "reopensTheQueueAndReconcilesAProcessedBroadcastWithoutPayingAgain"),
        ],
    ),
    (
        "feature/transfer", "com.profpay.feature.transfer.test", "com.profpay.feature.transfer.test",
        [("presentation.details.aml.AmlPdfTest", None)],
    ),
]

def install(apk_dir: Path, adb: list[str]) -> None:
    metadata = json.loads((apk_dir / "output-metadata.json").read_text())
    output, = metadata["elements"]
    subprocess.run(adb + ["install", "-r", "-t", str(apk_dir / output["outputFile"])], check=True)


def run_suite(
    adb: list[str],
    module: str,
    target: str,
    test_package: str,
    tests: list[tuple[str, str | None]],
    results: Path,
) -> None:
    print(f"{module}: running selected Android tests", flush=True)
    package = target.replace(".debug", "").removesuffix(".test")
    module_dir = REPO / module
    apk_root = module_dir / "build/outputs/apk"

    if module == "app":
        install(apk_root / "debug", adb)
    install(apk_root / "androidTest/debug", adb)

    classes = ",".join(
        f"{package}.{name}#{method}" if method is not None else f"{package}.{name}"
        for name, method in tests
    )
    logfile = results / f'{module.replace("/", "-")}.log'
    coverage_name = f"wallet-coverage-{os.getpid()}.ec"
    remote_file = f"/data/data/{target}/files/{coverage_name}"
    subprocess.run(adb + ["shell", "run-as", target, "mkdir", "-p", "files"], check=True)

    command = adb + [
        "shell", "am", "instrument", "-w",
        "-e", "coverage", "true",
        "-e", "coverageFile", remote_file,
        "-e", "class", classes,
        f"{test_package}/{RUNNER}",
    ]
    with logfile.open("wb") as stream:
        process = subprocess.run(command, stdout=stream, stderr=subprocess.STDOUT)

    output = logfile.read_text(errors="replace")
    passed = re.search(r"^OK \(([1-9][0-9]*) tests?\)", output, re.MULTILINE)
    specific_methods = all(method is not None for _, method in tests)
    if process.returncode or not passed or (specific_methods and int(passed[1]) != len(tests)):
        for line in output.splitlines():
            if line.startswith(("FAILURES", "Tests run:", "INSTRUMENTATION_CODE:", "Error: device", "adb:")):
                print(line, flush=True)
        raise SystemExit(f"Android test run failed in {module}. Runner log: {logfile}")

    data = subprocess.check_output(adb + ["exec-out", "run-as", target, "cat", f"files/{coverage_name}"])
    if not data.startswith(b"\x01\xc0\xc0") or len(data) <= 5:
        raise SystemExit(f"Invalid JaCoCo execution data for {module}")

    coverage_dir = module_dir / "build/outputs/code_coverage/debugAndroidTest/connected/wallet-suite"
    coverage_dir.mkdir(parents=True, exist_ok=True)
    (coverage_dir / "coverage.ec").write_bytes(data)
    print(f"{module}: {passed[1]} passed, {len(data)} bytes of coverage", flush=True)


def main() -> None:
    serial = os.environ.get("CODEX_ANDROID_SERIAL") or os.environ.get("ANDROID_SERIAL")
    if not serial:
        raise SystemExit("Set the serial of the dedicated test emulator")

    adb = [os.environ.get("CODEX_ANDROID_ADB", "adb"), "-s", serial]
    results = REPO / "build/reports/android-coverage-tests"
    results.mkdir(parents=True, exist_ok=True)

    for module, target, test_package, tests in SUITES:
        run_suite(adb, module, target, test_package, tests, results)


if __name__ == "__main__":
    main()
