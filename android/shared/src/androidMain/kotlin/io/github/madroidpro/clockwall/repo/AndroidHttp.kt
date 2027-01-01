package io.github.madroidpro.clockwall.repo

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

/** The app's HTTP client: OkHttp, no redirects followed automatically, no cleartext (the app's network security config blocks it too). */
fun androidHttpClient(): HttpClient = WallRepository.httpClient(OkHttp.create())
