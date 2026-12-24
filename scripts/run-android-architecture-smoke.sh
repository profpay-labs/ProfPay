#!/usr/bin/env bash
set -euo pipefail

mode=${1:?select upgrade, storage, ui, visual or receive}
results=${2:?test results directory}
root=$(cd -- "$(dirname -- "$0")/.." && pwd)
mkdir -p "$results"

: "${CODEX_ANDROID_ADB:?Run with the isolated Android test runner}"
: "${CODEX_ANDROID_SERIAL:?Run with the isolated Android test runner}"

adb() {
    timeout --kill-after=2s "${PROFPAY_ADB_TIMEOUT:-15s}" "$CODEX_ANDROID_ADB" -s "$CODEX_ANDROID_SERIAL" "$@"
}

metadata() {
    python3 - "$1/output-metadata.json" "$2" <<'PYTHON'
import json
import sys

with open(sys.argv[1]) as file:
    data = json.load(file)

print(data["elements"][0]["outputFile"] if sys.argv[2] == "output" else data["applicationId"])
PYTHON
}

install() {
    PROFPAY_ADB_TIMEOUT=30s adb install --no-streaming -r -t "$1/$(metadata "$1" output)"
}

verify() {
    local package=$1 selectors=$2 expected=$3 result=$4
    shift 4
    printf "Running %s (%s tests)\n" "$result" "$expected"
    PROFPAY_ADB_TIMEOUT=55s adb shell am instrument -w -e class "$selectors" "$@" "$package/androidx.test.runner.AndroidJUnitRunner" |
        tee "$results/$result"
    grep -Eq "^OK \($expected tests?\)" "$results/$result"
}

printf "Reading network state of the isolated AVD\n"
original_airplane=$(adb shell settings get global airplane_mode_on | tr -d '\r')
original_wifi=$(adb shell settings get global wifi_on | tr -d '\r')
original_screen_timeout=$(adb shell settings get system screen_off_timeout | tr -d '\r')
record_crashes() {
    adb logcat -b crash -d -t 150 | awk '
        /Process: com[.]profpay[.]wallet[.]debug(,|:)/ { printing = 1 }
        /Process:/ && !/Process: com[.]profpay[.]wallet[.]debug(,|:)/ { printing = 0 }
        printing && /Process:/ { print "Test process: com.profpay.wallet.debug" }
        printing && match($0, /[[:alnum:]_.$]+(Exception|Error)/) { print substr($0, RSTART, RLENGTH) }
        printing && match($0, /[[:space:]]at [[:alnum:]_.$]+[(][^)]*[)]/) { print substr($0, RSTART, RLENGTH) }
    '
}

restore_network() {
    local status=$?
    if (( status != 0 )); then
        record_crashes > "$results/android-crash-summary.log" || true
    fi

    if [[ "$original_screen_timeout" == null ]]; then
        adb shell settings delete system screen_off_timeout >/dev/null
    else
        adb shell settings put system screen_off_timeout "$original_screen_timeout"
    fi
    adb shell am force-stop com.profpay.wallet.debug
    adb shell am force-stop com.profpay.wallet.staging
    if [[ "$original_airplane" == 0 ]]; then
        adb shell cmd connectivity airplane-mode disable >/dev/null
    fi
    if [[ "$original_wifi" == 1 || "$original_wifi" == 2 ]]; then
        adb shell svc wifi enable
    fi
}
trap restore_network EXIT

printf "Disabling network on the isolated AVD\n"
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
adb shell settings put system screen_off_timeout 2147483647
adb shell input keyevent KEYCODE_WAKEUP
adb shell dumpsys power | awk '/^  mWakefulness=/{print; awake = ($0 ~ /Awake/)} END {exit !awake}'


app="$root/app/build/outputs/apk"
transfer="$root/data/transfer/build/outputs/apk/androidTest/debug"
app_test=$(metadata "$app/androidTest/debug" package)
transfer_test=$(metadata "$transfer" package)
fixture=$(python3 -c 'import secrets; print(secrets.token_hex(12))')
upgrade=com.profpay.wallet.recovery.ArchitectureUpgradeTest

if [[ "$mode" == upgrade ]]; then
    baseline=${3:?path to the previous Debug APK}
    printf "Installing previous Debug APK\n"
    PROFPAY_ADB_TIMEOUT=35s adb install --no-streaming -r -t "$baseline"
    install "$app/androidTest/debug"
    verify "$app_test" "$upgrade#seedPreviousApk" 1 before-upgrade.log -e architectureFixture "$fixture"

    printf "Updating Debug APK in place\n"
    install "$app/debug"
    verify "$app_test" "$upgrade#readsExistingRoomTasksAndBackupAfterUpdate" 1 after-upgrade.log -e architectureFixture "$fixture"
    exit
fi

wallet=com.profpay.wallet
ui=$wallet.presentation.ui
cases=(
    "$wallet.notification.NotificationRouteStorageTest#coldPrivateTapRequiresTheMainPinAndWaitsForTheExactWalletAndLog"
    "$wallet.workers.WorkerCompatibilityTest#hiltFactoryResolvesTheWorkerNamesPersistedBeforeTheRefactoring"
    "$wallet.workers.AutomaticAmlRecoveryTest"
    "$wallet.recovery.WalletSelectionStorageTest"
    "$wallet.recovery.SeedWalletOnboardingTest#seedImportFinishesConfirmedMergeAfterClientAndRoomAreReopened"
    "$wallet.recovery.EnrollmentStorageTest#walletFileRestoresOriginalRowsAndNeverReplacesAnotherReserve"
    "$wallet.recovery.EnrollmentStorageTest#reserveMigratesAndRestoresWithoutReplacingAnotherAddress"
    "$wallet.recovery.EnrollmentStorageTest#everySupportedUpgradePreservesWalletAndHistory"
    "$wallet.recovery.EnrollmentStorageTest#approvedBackupMergeResumesAfterLocalRollbackAndKeepsWalletReserveAndHistory"
    "$ui.navigation.OnboardingNavigationCompatibilityTest#firstLaunchRestoresBackupAndSeedRecovery"
    "$ui.navigation.WalletNavigationCompatibilityTest#restoresTheOldCellAndArchiveRoutesAndTheSelectedAsset"
    "$ui.navigation.WalletNavigationCompatibilityTest#restoresSendAndReceiveWithTheOriginalCellAndAsset"
    "$ui.navigation.WalletNavigationCompatibilityTest#restoresSystemTrxHistoryAndUpdatesItsSelectedOperationFromPush"
    "$ui.navigation.ContractNavigationCompatibilityTest#restoresTheDealAndSavedNotificationAndReopensWithoutReplacingTheEntry"
    "$ui.navigation.SettingsNavigationCompatibilityTest#restoresDevicesWithTheAfterMergeArgument"
)
transfer_service=com.profpay.data.transfer.service
transfer_cases=(
    "$transfer_service.TransferRecoveryRoomTest#aConfirmedReceiptCannotBeSweptTwice"
    "$transfer_service.TransferRecoveryRoomTest#canonicalRequestSurvivesUnavailableStatusAndDatabaseRestart"
    "$transfer_service.BalanceRefreshQueueTest"
    "$transfer_service.SotActivationRoomTest#reopensTheQueueAndReconcilesAProcessedBroadcastWithoutPayingAgain"
)

if [[ "$mode" == storage ]]; then
    install "$app/debug"
    install "$app/androidTest/debug"
    install "$transfer"
    verify "$app_test" "$(IFS=,; printf '%s' "${cases[*]}")" 18 app-storage.log
    verify "$transfer_test" "$(IFS=,; printf '%s' "${transfer_cases[*]}")" 5 transfer-device.log

    install "$app/staging"
    adb shell am start -W -n com.profpay.wallet.staging/com.profpay.wallet.MainActivity |
        tee "$results/staging-start.log"
    grep -q '^Status: ok' "$results/staging-start.log"
    adb shell pidof com.profpay.wallet.staging > "$results/staging-pid.txt"
    exit
fi

if [[ "$mode" == ui ]]; then
    verify "$app_test" "$ui.connection.OfflineModeTest" 3 offline-device.log
    verify "$app_test" "$ui.screens.settings.SettingsProfileTest#amlAndBiometryKeepExistingPreferencesAcrossNavigation"         1 settings-device.log
    exit
fi

if [[ "$mode" == visual ]]; then
    visual=(
        "$ui.screens.wallet.ReceiveTest#bothThemesKeepLayoutAndEncodeTheSelectedAddressUnderTheLogo"
        "$ui.screens.wallet.WalletArchiveTest#bothThemesKeepTabLayoutAndFundedTrxCellOpensTheExactRoute"
        "$wallet.notification.ContractNotificationTest"
    )
    verify "$app_test" "$(IFS=,; printf '%s' "${visual[*]}")" 4 visual-device.log
    exit
fi

[[ "$mode" == receive ]] || { printf 'Unknown Android check: %s\n' "$mode" >&2; exit 2; }
record_crashes > "$results/android-crash-before-receive.log"

receive=(
    "$ui.screens.wallet.ReceiveTest#navigationLoadsTheOwningWalletAndCopiesTheUnformattedAddress"
    "$ui.screens.wallet.ReceiveTest#invalidChecksumCannotBeDisplayedOrShared"
)
verify "$app_test" "$(IFS=,; printf '%s' "${receive[*]}")" 2 receive-device.log
