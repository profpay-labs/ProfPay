package com.profpay.data.user.api

import com.profpay.data.user.dto.OnboardUserRequestDto
import com.profpay.data.user.dto.OnboardUserResponseDto
import com.profpay.data.user.dto.ProfileChallengeRequest
import com.profpay.data.user.dto.ProfileChallengeResponse
import com.profpay.data.user.dto.ProfileRestoreRequest
import com.profpay.data.user.dto.ProfileRestoreResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Публичные API endpoints для пользователей.
 * Не требуют авторизации кошельком.
 */
interface PublicUserApi {
    @POST("users/profile-restore/challenge")
    suspend fun requestProfileChallenge(@Body request: ProfileChallengeRequest): Response<ProfileChallengeResponse>

    @POST("users/profile-restore/local/enroll")
    suspend fun enrollLocal(@Body request: ProfileRestoreRequest): Response<ProfileRestoreResponse>

    @POST("users/profile-restore/local")
    suspend fun restoreLocal(@Body request: ProfileRestoreRequest): Response<ProfileRestoreResponse>

    @POST("users/profile-restore/backup")
    suspend fun restoreBackup(@Body request: ProfileRestoreRequest): Response<ProfileRestoreResponse>

    @POST("users/profile-restore/enroll")
    suspend fun enroll(@Body request: ProfileRestoreRequest): Response<ProfileRestoreResponse>

    @POST("users/profile-restore")
    suspend fun restoreProfile(@Body request: ProfileRestoreRequest): Response<ProfileRestoreResponse>

    /**
     * Онбординг пользователя с созданием кошелька.
     * Полный процесс регистрации при первом запуске приложения:
     * 1. Создание пользователя
     * 2. Регистрация устройства
     * 3. Принятие соглашения
     * 4. Создание кошелька с адресами
     */
    @POST("users/onboard")
    suspend fun onboardUser(
        @Body request: OnboardUserRequestDto,
    ): Response<OnboardUserResponseDto>
}
