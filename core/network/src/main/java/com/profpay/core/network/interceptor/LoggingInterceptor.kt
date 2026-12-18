package com.profpay.core.network.interceptor

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LoggingInterceptor @Inject constructor() : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val start = System.nanoTime()
        val response = chain.proceed(request)
        val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)

        Log.d("NetworkLog", "HTTP ${request.method} status=${response.code} durationMs=$elapsed")
        return response
    }
}
