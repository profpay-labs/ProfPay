package com.profpay.domain.wallet.exception

import java.io.IOException

class BackupImportInterrupted : Exception()

class DifferentBackupFile : Exception()

class ReserveConflict : Exception()

class WrongDrive : IOException()

class DriveBackupDestinationUnavailable(cause: Throwable? = null) : IOException(cause)
