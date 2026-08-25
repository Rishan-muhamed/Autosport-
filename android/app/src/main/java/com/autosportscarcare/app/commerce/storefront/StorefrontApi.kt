package com.autosportscarcare.app.commerce.storefront

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface StorefrontApi {
    @POST("graphql.json")
    suspend fun queryProducts(
        @Header("X-Shopify-Storefront-Access-Token") token: String,
        @Body body: RequestBody,
    ): Response<ResponseBody>

    @POST("graphql.json")
    suspend fun queryCart(
        @Header("X-Shopify-Storefront-Access-Token") token: String,
        @Body body: RequestBody,
    ): Response<ResponseBody>
}
