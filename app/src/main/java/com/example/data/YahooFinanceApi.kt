package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class YahooChartResponse(
    @Json(name = "chart") val chart: YahooChartBody?
)

@JsonClass(generateAdapter = true)
data class YahooChartBody(
    @Json(name = "result") val result: List<YahooChartResult>?,
    @Json(name = "error") val error: YahooChartError?
)

@JsonClass(generateAdapter = true)
data class YahooChartError(
    @Json(name = "code") val code: String?,
    @Json(name = "description") val description: String?
)

@JsonClass(generateAdapter = true)
data class YahooChartResult(
    @Json(name = "meta") val meta: YahooChartMeta?,
    @Json(name = "timestamp") val timestamp: List<Long>?,
    @Json(name = "indicators") val indicators: YahooIndicators?
)

@JsonClass(generateAdapter = true)
data class YahooChartMeta(
    @Json(name = "symbol") val symbol: String?,
    @Json(name = "longName") val longName: String?,
    @Json(name = "shortName") val shortName: String?,
    @Json(name = "currency") val currency: String?,
    @Json(name = "regularMarketPrice") val regularMarketPrice: Double?,
    @Json(name = "regularMarketTime") val regularMarketTime: Long? = null,
    @Json(name = "gmtoffset") val gmtOffset: Long? = null,
    @Json(name = "chartPreviousClose") val chartPreviousClose: Double?,
    @Json(name = "previousClose") val previousClose: Double?,
    @Json(name = "regularMarketDayHigh") val regularMarketDayHigh: Double?,
    @Json(name = "regularMarketDayLow") val regularMarketDayLow: Double?,
    @Json(name = "regularMarketVolume") val regularMarketVolume: Long?,
    @Json(name = "fiftyTwoWeekHigh") val fiftyTwoWeekHigh: Double?,
    @Json(name = "fiftyTwoWeekLow") val fiftyTwoWeekLow: Double?
)

@JsonClass(generateAdapter = true)
data class YahooIndicators(
    @Json(name = "quote") val quote: List<YahooQuote>?
)

@JsonClass(generateAdapter = true)
data class YahooQuote(
    @Json(name = "open") val open: List<Double?>?,
    @Json(name = "high") val high: List<Double?>?,
    @Json(name = "low") val low: List<Double?>?,
    @Json(name = "close") val close: List<Double?>?,
    @Json(name = "volume") val volume: List<Long?>?
)

@JsonClass(generateAdapter = true)
data class YahooSearchResponse(
    @Json(name = "news") val news: List<YahooSearchNewsItem>?
)

@JsonClass(generateAdapter = true)
data class YahooSearchNewsItem(
    @Json(name = "title") val title: String?,
    @Json(name = "publisher") val publisher: String?,
    @Json(name = "link") val link: String?,
    @Json(name = "providerPublishTime") val providerPublishTime: Long?
)

interface YahooFinanceApi {
    @GET("v8/finance/chart/{ticker}")
    suspend fun getChart(
        @Path("ticker") ticker: String,
        @Query("range") range: String,
        @Query("interval") interval: String,
        @Query("includePrePost") includePrePost: Boolean = false
    ): YahooChartResponse

    @GET("v1/finance/search")
    suspend fun searchNews(
        @Query("q") query: String,
        @Query("quotesCount") quotesCount: Int = 1,
        @Query("newsCount") newsCount: Int = 6
    ): YahooSearchResponse
}

object YahooFinanceClient {
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "application/json, application/xml, text/xml, */*")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    val primaryApi: YahooFinanceApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://query1.finance.yahoo.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(YahooFinanceApi::class.java)
    }

    val fallbackApi: YahooFinanceApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://query2.finance.yahoo.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(YahooFinanceApi::class.java)
    }
}

