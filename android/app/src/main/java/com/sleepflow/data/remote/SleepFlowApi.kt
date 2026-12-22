package com.sleepflow.data.remote

import com.sleepflow.data.remote.dto.AccountDeletionResponseDto
import com.sleepflow.data.remote.dto.AuthTokenResponseDto
import com.sleepflow.data.remote.dto.AuthUserDto
import com.sleepflow.data.remote.dto.InterestUpdateRequestDto
import com.sleepflow.data.remote.dto.InterestUpdateResponseDto
import com.sleepflow.data.remote.dto.LoginRequestDto
import com.sleepflow.data.remote.dto.ProfileResponseDto
import com.sleepflow.data.remote.dto.ProfileUpdateRequestDto
import com.sleepflow.data.remote.dto.RefreshTokenRequestDto
import com.sleepflow.data.remote.dto.RegisterRequestDto
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST

interface SleepFlowApi {

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequestDto): AuthTokenResponseDto

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequestDto): AuthTokenResponseDto

    @POST("auth/refresh")
    suspend fun refresh(@Body request: RefreshTokenRequestDto): AuthTokenResponseDto

    @GET("auth/me")
    suspend fun getMe(): AuthUserDto

    @GET("profile")
    suspend fun getProfile(): ProfileResponseDto

    @PATCH("profile")
    suspend fun updateProfile(@Body request: ProfileUpdateRequestDto): ProfileResponseDto

    @DELETE("profile")
    suspend fun deleteProfile(): AccountDeletionResponseDto

    @POST("profile/interests")
    suspend fun saveInterests(@Body request: InterestUpdateRequestDto): InterestUpdateResponseDto
}
