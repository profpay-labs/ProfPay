# Проверка TRON TLS после R8

`TronTlsInstrumentation` запускается в процессе установленного `com.profpay.wallet.verification`. Тест читает текущие блоки через `Wallet`, `WalletSolidity` и штатный `TrustedSolidityRpc`. Для каждого ответа проверяется наличие TLS-сессии и соответствие адреса. У приложения должен быть выключен `debuggable`.

Подготовьте проверочный Release c `-PprofpayVerificationBuild=true` и compile-only classpath из классов `:core:tron` и разрешённых Gradle артефактов Kotlin, Trident, Protobuf и gRPC. Тестовый APK содержит только инструментальный тест. Клиенты TRON и gRPC загружаются из установленного приложения.

```bash
bash scripts/tron-tls/prepare-apks.sh VERIFICATION_APK "$TRON_COMPILE_CLASSPATH" LOCAL_FIXTURE_DIR

/home/d1mpi/.codex/bin/android-ui bash scripts/tron-tls/run-device.sh \
  LOCAL_FIXTURE_DIR/verification-avd.apk LOCAL_FIXTURE_DIR/tests-avd.apk RESULTS_DIR
```

Подготовка подписывает копию проверочного APK и тест одним временным сертификатом и сверяет хеши всех DEX. Используйте ту же пару APK при повторном прогоне на том же AVD. Успешный запуск пишет `wallet_tls=PASS` и высоты блоков в `instrumentation.txt`.

Для проверки требуется сетевой доступ к двум боевым gRPC-адресам. Тест выполняет только `GetNowBlock2` и не открывает ключи кошелька.
