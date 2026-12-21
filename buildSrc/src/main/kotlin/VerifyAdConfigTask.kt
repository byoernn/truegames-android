import io.github.byoernn.truegames.ads.AdIds
import io.github.byoernn.truegames.ads.AdMode
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.api.file.RegularFileProperty

/**
 * DoD M0: build-time check of ad IDs. Release in mode A has no AdMob app ID and no ads SDK
 * on the runtime classpath; debug and beta may only use Google's test IDs.
 */
abstract class VerifyAdConfigTask : DefaultTask() {
    @get:Input abstract val buildType: Property<String>
    @get:Input abstract val adMode: Property<String>
    @get:Input abstract val appId: Property<String>
    @get:Input abstract val runtimeModules: ListProperty<String>
    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val mode = AdMode.valueOf(adMode.get())
        AdIds.violation(buildType.get(), mode, appId.get())?.let { throw GradleException(it) }
        if (buildType.get() == "release" && mode == AdMode.A_NO_ADS) {
            val ads = runtimeModules.get().filter {
                it.startsWith("com.google.android.gms:play-services-ads") || it.startsWith("com.google.android.ump:")
            }
            if (ads.isNotEmpty()) throw GradleException("Release im Modus A enthält ein Ads-SDK: $ads")
        }
        report.get().asFile.writeText("OK ${buildType.get()} ${mode.name} appId='${appId.get()}'\n")
    }
}
