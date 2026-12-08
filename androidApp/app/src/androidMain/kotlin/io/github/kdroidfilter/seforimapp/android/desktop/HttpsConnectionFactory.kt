// Android's side of desktop's network/src/jvmMain/.../network/HttpsConnectionFactory.kt (Zayit's network module), for
// Pardes desktop's files that Android compiles as they are: the same object, in the same package. Android's connections
// trust the system's roots by themselves, where desktop gives its own (TrustedRootsSSL, the OS's store on the JVM).
package io.github.kdroidfilter.seforimapp.network

import java.net.HttpURLConnection
import java.net.URI

/** Opens connections: on Android, as they come, with the system's trusted roots. */
object HttpsConnectionFactory {
    /** A connection to [urlString], configured by [configure]. */
    fun openConnection(
        urlString: String,
        configure: (HttpURLConnection.() -> Unit)? = null,
    ): HttpURLConnection = (URI(urlString).toURL().openConnection() as HttpURLConnection).also { configure?.invoke(it) }
}
