package com.capsula.app.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

// Описание REST API для Retrofit. suspend-функция: запрос выполняется в корутине и не блокирует UI.
interface QuotesApiService {

    // GET https://dummyjson.com/quotes?limit=20&skip=40
    @GET("quotes")
    suspend fun getQuotes(
        @Query("limit") limit: Int,
        @Query("skip") skip: Int,
    ): QuotesResponse

    companion object {
        const val BASE_URL = "https://dummyjson.com/"
    }
}
