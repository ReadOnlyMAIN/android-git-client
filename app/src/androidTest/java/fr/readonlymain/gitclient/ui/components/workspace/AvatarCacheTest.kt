package fr.readonlymain.gitclient.ui.components.workspace

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Path.Companion.toOkioPath
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class AvatarCacheTest {
    @Test
    fun avatar_urls_request_the_display_size() {
        assertThat(avatarImageUrl("123+octocat@users.noreply.github.com", 120))
            .isEqualTo("https://github.com/octocat.png?size=120")
        assertThat(avatarImageUrl("test@example.com", 120))
            .isEqualTo("https://www.gravatar.com/avatar/55502f40dc8b7c769880b10874abc9d0?d=404&s=120")
    }

    @Test
    fun avatar_disk_cache_survives_loader_restart_and_works_offline() {
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = Files.createTempDirectory(context.cacheDir.toPath(), "avatar-cache")
            val networkRequests = AtomicInteger()
            val png = ByteArrayOutputStream().use { output ->
                val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                    output.toByteArray()
                } finally {
                    bitmap.recycle()
                }
            }

            fun newLoader(online: Boolean): ImageLoader {
                val client = OkHttpClient.Builder().addInterceptor { chain ->
                    networkRequests.incrementAndGet()
                    if (!online) throw IOException("Offline")
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(png.toResponseBody("image/png".toMediaType()))
                        .build()
                }.build()
                return ImageLoader.Builder(context)
                    .diskCache { DiskCache.Builder().directory(directory.toOkioPath()).build() }
                    .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
                    .build()
            }

            val avatar = ImageRequest.Builder(context)
                .data(avatarImageUrl("test@example.com", 80))
                .build()

            try {
                for ((index, online) in listOf(true, true, false).withIndex()) {
                    val loader = newLoader(online)
                    try {
                        val expected = if (index == 0) DataSource.NETWORK else DataSource.DISK
                        val result = loader.execute(avatar) as SuccessResult
                        assertThat(result.dataSource).isEqualTo(expected)
                        assertThat(networkRequests.get()).isEqualTo(1)

                        if (!online) {
                            val uncached = avatar.newBuilder()
                                .data(avatarImageUrl("uncached@example.com", 80))
                                .build()
                            assertThat(loader.execute(uncached)).isInstanceOf(ErrorResult::class.java)
                            assertThat(networkRequests.get()).isEqualTo(2)
                        }
                    } finally {
                        loader.shutdown()
                        loader.diskCache?.shutdown()
                    }
                }
            } finally {
                directory.toFile().deleteRecursively()
            }
        }
    }
}
