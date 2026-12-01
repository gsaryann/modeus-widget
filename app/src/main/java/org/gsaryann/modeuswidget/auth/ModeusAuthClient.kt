package org.gsaryann.modeuswidget.auth

import android.util.Log
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import org.json.JSONObject
import java.time.Instant
import java.util.Base64
import java.util.concurrent.TimeUnit

class ModeusAuthClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(InMemoryCookieJar())
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    fun login(username: String, password: CharArray): AuthResult {
        try {
            if (username.isBlank() || password.isEmpty()) return AuthResult.InvalidCredentials
            val state = randomValue()
            val nonce = randomValue()
            val authorizeUrl = AUTHORIZE_URL.toHttpUrl().newBuilder()
                .addQueryParameter("response_type", "id_token token")
                .addQueryParameter("client_id", CLIENT_ID)
                .addQueryParameter("redirect_uri", REDIRECT_URI)
                .addQueryParameter("scope", "openid")
                .addQueryParameter("state", state)
                .addQueryParameter("nonce", nonce)
                .build()

            val authorize = executeGet(authorizeUrl)
            val loginUrl = authorize.location?.let { authorizeUrl.resolve(it) }
                ?: return AuthResult.Failure("Сервис авторизации изменил ответ.")
            if (!isAllowedUrl(loginUrl.toString())) return AuthResult.Failure("Перенаправление на неизвестный адрес заблокировано.")

            val loginPage = executeGetFollowingRedirects(loginUrl)
            val html = loginPage.body
            if (requiresInteraction(html)) {
                return AuthResult.InteractionRequired("Сервис запросил дополнительное подтверждение. Завершите вход через официальный сайт Modeus.")
            }
            val document = Jsoup.parse(html, loginPage.url.toString())
            val loginForm = document.selectFirst("form#loginForm")
                ?: return AuthResult.Failure("Не найдена ожидаемая форма входа Modeus.")

            val loginAction = resolveAllowed(loginPage.url, loginForm.attr("action"))
                ?: return AuthResult.Failure("Адрес формы входа не прошёл проверку безопасности.")
            val loginFields = formFields(loginForm)
            loginFields["UserName"] = username
            loginFields["Password"] = String(password)
            if (!loginFields.containsKey("AuthMethod")) loginFields["AuthMethod"] = "FormsAuthentication"

            val loginResponse = executePostFollowingRedirects(loginAction, loginFields)
            if (loginResponse.code == 401 || loginResponse.code == 403) return AuthResult.InvalidCredentials
            if (requiresInteraction(loginResponse.body)) {
                return AuthResult.InteractionRequired("Требуется дополнительное подтверждение входа. Автоматический вход остановлен.")
            }

            val samlDocument = Jsoup.parse(loginResponse.body, loginResponse.url.toString())
            val samlForm = samlDocument.select("form").firstOrNull {
                it.selectFirst("input[name=SAMLResponse]") != null
            } ?: return if (looksLikeCredentialError(loginResponse.body)) {
                AuthResult.InvalidCredentials
            } else {
                AuthResult.Failure("Провайдер авторизации не вернул ожидаемый SAML-ответ.")
            }

            val samlAction = resolveAllowed(loginResponse.url, samlForm.attr("action"))
                ?: return AuthResult.Failure("Адрес SAML-формы не прошёл проверку безопасности.")
            val samlResponse = executePost(samlAction, formFields(samlForm))
            val nextLocation = samlResponse.location?.let { samlAction.resolve(it) }
                ?: return AuthResult.Failure("Не получено перенаправление после SAML.")
            if (!isAllowedUrl(nextLocation.toString())) return AuthResult.Failure("SAML перенаправил на неизвестный адрес.")

            val tokenRedirect = executeGet(nextLocation)
            val finalLocation = tokenRedirect.location
                ?: return AuthResult.Failure("Сервис не вернул токены авторизации.")
            val finalUrl = nextLocation.resolve(finalLocation)
                ?.takeIf { isAllowedUrl(it.toString()) }
                ?: return AuthResult.Failure("Финальное перенаправление не прошло проверку безопасности.")
            val tokenValues = parseFragment(finalUrl.fragment.orEmpty())
            if (tokenValues["state"] != state) return AuthResult.Failure("Проверка state не пройдена.")
            val idToken = tokenValues["id_token"].orEmpty()
            if (idToken.isBlank()) return AuthResult.Failure("Ответ авторизации не содержит ID token.")
            val tokenType = tokenValues["token_type"].orEmpty().ifBlank { "Bearer" }
            if (tokenType.any { it.isWhitespace() }) return AuthResult.Failure("Ответ авторизации содержит некорректный тип токена.")
            if (!tokenHasExpectedNonce(idToken, nonce)) {
                return AuthResult.Failure("Проверка nonce не пройдена.")
            }

            val expiresAt = Instant.now().plusSeconds(tokenValues["expires_in"]?.toLongOrNull() ?: 3300L)
            val authCookies = (http.cookieJar as? InMemoryCookieJar)?.allCookies().orEmpty()
            val cookie = authCookies.firstOrNull { it.name == "commonAuthId" }?.value
            val personIdPresent = runCatching { extractPersonIdClaim(idToken).isNotBlank() }.getOrDefault(false)
            Log.i(
                "ModeusAuth",
                "token response idTokenPresent=true accessTokenPresent=${!tokenValues["access_token"].isNullOrBlank()} " +
                    "tokenType=${if (tokenType.equals("Bearer", ignoreCase = true)) "Bearer" else "other"} " +
                    "expiresInPresent=${tokenValues["expires_in"]?.toLongOrNull() != null} personIdPresent=$personIdPresent " +
                    "cookieNames=${authCookies.map { it.name }.distinct().sorted().joinToString(",")}; " +
                    "persisted=ID-token,commonAuthId"
            )
            return AuthResult.Success(SessionMaterial(idToken, cookie, expiresAt, tokenType))
        } catch (_: SecurityException) {
            return AuthResult.Failure("Запрос заблокирован проверкой адреса сервера.")
        } catch (_: Exception) {
            return AuthResult.Failure("Не удалось выполнить вход. Проверьте соединение и попробуйте ещё раз.")
        } finally {
            password.fill('\u0000')
        }
    }

    private fun executeGet(url: HttpUrl): HttpResult {
        if (!isAllowedUrl(url.toString())) throw SecurityException("Untrusted host")
        val response = http.newCall(Request.Builder().url(url).get().build()).execute()
        return response.toResult()
    }

    private fun executePost(url: HttpUrl, fields: Map<String, String>): HttpResult {
        if (!isAllowedUrl(url.toString())) throw SecurityException("Untrusted host")
        val body = FormBody.Builder().apply { fields.forEach { (key, value) -> add(key, value) } }.build()
        val response = http.newCall(Request.Builder().url(url).post(body).build()).execute()
        return response.toResult()
    }

    private fun executeGetFollowingRedirects(start: HttpUrl): HttpResult {
        var current = start
        repeat(MAX_REDIRECTS) {
            val result = executeGet(current)
            if (result.code !in REDIRECT_CODES || result.location == null) return result
            current = current.resolve(result.location)
                ?.takeIf { isAllowedUrl(it.toString()) }
                ?: throw SecurityException("Untrusted redirect")
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun executePostFollowingRedirects(start: HttpUrl, fields: Map<String, String>): HttpResult {
        var current = start
        var result = executePost(current, fields)
        var redirects = 0
        while (result.code in REDIRECT_CODES && result.location != null && redirects++ < MAX_REDIRECTS) {
            current = current.resolve(result.location)
                ?.takeIf { isAllowedUrl(it.toString()) }
                ?: throw SecurityException("Untrusted redirect")
            result = executeGet(current)
        }
        if (result.code in REDIRECT_CODES) throw IllegalStateException("Too many redirects")
        return result
    }

    private fun Response.toResult(): HttpResult = use {
        HttpResult(code, header("Location"), body?.string().orEmpty(), request.url)
    }

    private fun formFields(form: org.jsoup.nodes.Element): LinkedHashMap<String, String> {
        val fields = linkedMapOf<String, String>()
        for (input in form.select("input[name]")) {
            if (input.hasAttr("disabled")) continue
            fields[input.attr("name")] = input.attr("value")
        }
        for (select in form.select("select[name]")) {
            val selected = select.selectFirst("option[selected]") ?: select.selectFirst("option")
            if (selected != null) fields[select.attr("name")] = selected.attr("value")
        }
        return fields
    }

    private fun resolveAllowed(base: HttpUrl, action: String): HttpUrl? =
        base.resolve(action.ifBlank { base.toString() })?.takeIf { isAllowedUrl(it.toString()) }

    private fun requiresInteraction(html: String): Boolean {
        val text = html.lowercase()
        return listOf("captcha", "multi-factor", "multifactor", "two-factor", "многофактор", "одноразовый код")
            .any { it in text }
    }

    private fun looksLikeCredentialError(html: String): Boolean {
        val text = html.lowercase()
        return listOf("invalid username or password", "incorrect password", "неверный пароль", "неверное имя пользователя")
            .any { it in text }
    }

    private data class HttpResult(val code: Int, val location: String?, val body: String, val url: HttpUrl)

    private class InMemoryCookieJar : CookieJar {
        private val cookies = linkedMapOf<String, MutableList<Cookie>>()

        @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val current = this.cookies.getOrPut(url.host) { mutableListOf() }
            cookies.forEach { incoming ->
                current.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                if (!incoming.expiresAt.let { it <= System.currentTimeMillis() }) current.add(incoming)
            }
        }

        @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> =
            cookies.values.flatten().filter { it.matches(url) }

        @Synchronized fun allCookies(): List<Cookie> = cookies.values.flatten().toList()
    }

    companion object {
        private const val AUTHORIZE_URL = "https://auth.modeus.org/oauth2/authorize"
        private const val REDIRECT_URI = "https://utmn.modeus.org/schedule-calendar/"
        private const val CLIENT_ID = "sKir7YQnOUu4G0eCfn3tTxnBfzca"
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val allowedHosts = setOf("auth.modeus.org", "fs.utmn.ru", "utmn.modeus.org")

        internal fun isAllowedUrl(value: String): Boolean {
            val url = value.toHttpUrlOrNullSafe() ?: return false
            return url.isHttps && url.host in allowedHosts
        }

        internal fun parseFragment(fragment: String): Map<String, String> =
            fragment.split('&').mapNotNull { part ->
                val key = part.substringBefore('=', "")
                if (key.isBlank()) return@mapNotNull null
                val value = part.substringAfter('=', "")
                URLDecoder.decode(key, StandardCharsets.UTF_8.name()) to
                    URLDecoder.decode(value, StandardCharsets.UTF_8.name())
            }.toMap()

        private fun tokenHasExpectedNonce(token: String, expected: String): Boolean = try {
            val payload = token.split('.')[1]
            val decoded = Base64.getUrlDecoder().decode(payload)
            JSONObject(String(decoded, StandardCharsets.UTF_8)).optString("nonce") == expected
        } catch (_: Exception) {
            false
        }

        private fun extractPersonIdClaim(token: String): String {
            val payload = token.split('.')[1]
            val decoded = Base64.getUrlDecoder().decode(payload)
            return JSONObject(String(decoded, StandardCharsets.UTF_8)).optString("person_id")
        }

        private fun randomValue(): String {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        private fun String.toHttpUrlOrNullSafe(): HttpUrl? = try {
            toHttpUrl()
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
