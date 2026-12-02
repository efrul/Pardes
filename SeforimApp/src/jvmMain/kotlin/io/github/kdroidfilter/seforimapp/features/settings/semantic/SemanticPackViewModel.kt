package io.github.kdroidfilter.seforimapp.features.settings.semantic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nucleusframework.core.runtime.AppRestarter.restartApplication
import dev.nucleusframework.core.runtime.SingleInstanceManager
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.InstalledPack
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.PackProblem
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.PackUpdate
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.PendingSemanticPack
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.SemanticPackInstaller
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.SemanticPackReleases
import io.github.kdroidfilter.seforimapp.framework.database.LibraryLocation
import io.github.kdroidfilter.seforimapp.framework.di.AppScope
import io.github.kdroidfilter.seforimapp.logger.warnln
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Settings › ניהול נתונים: Pardes's semantic search, the pack beside the library ([InstalledPack]), the newest pack for
 * the library installed ([SemanticPackReleases]), and installing one, downloaded or from files the user downloaded
 * ([SemanticPackInstaller]); it goes in at the next start ([PendingSemanticPack]).
 */
@ContributesIntoMap(AppScope::class)
@ViewModelKey
@Inject
class SemanticPackViewModel(
    private val appSettings: AppSettings,
) : ViewModel() {
    sealed interface Available {
        data object Checking : Available

        /** The newest pack; [update] when the pack in use becomes it by a small update, downloaded in place of the pack. */
        data class Pack(
            val pack: SemanticPackReleases.Available,
            val update: PackUpdate? = null,
        ) : Available

        /** No pack released yet. */
        data object NoneYet : Available

        /** Neither the GitHub API nor the site's list could be read. */
        data object Unreachable : Available
    }

    sealed interface Work {
        data object Idle : Work

        data class Downloading(
            val read: Long,
            val total: Long,
        ) : Work

        data class Unpacking(
            val progress: Float,
        ) : Work

        /** Unpacked and checked, waiting for the next start; [pack] its number, when its manifest gave one. */
        data class Ready(
            val pack: Int? = null,
        ) : Work

        data class Failed(
            val problem: Throwable,
        ) : Work
    }

    data class State(
        val hasLibrary: Boolean = true,
        val installed: InstalledPack = InstalledPack.None,
        val available: Available = Available.Checking,
        val work: Work = Work.Idle,
        /** Why the last start did not put the pack in place, or null. */
        val startFailure: String? = null,
        /** Whether a start without a pack in use opens the settings on the card ([SemanticPackPrompt]). */
        val promptAtStart: Boolean = true,
    ) {
        val busy: Boolean get() = work is Work.Downloading || work is Work.Unpacking
    }

    private val releases = SemanticPackReleases()
    private val _state = MutableStateFlow(State(promptAtStart = appSettings.isSemanticPackPromptEnabled()))
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val waiting = PendingSemanticPack.read()?.let { Work.Ready(SemanticPackInstaller.stagedInfo(it.libraryDir)?.pack) }
            _state.update { it.copy(startFailure = PendingSemanticPack.takeFailure(), work = waiting ?: it.work) }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = LibraryLocation.currentDir(appSettings)
            val hasLibrary = LibraryLocation.exists(dir)
            val installed = InstalledPack.read(dir)
            _state.update { it.copy(hasLibrary = hasLibrary, installed = installed) }
            // Without a library the card asks for it, and offers no pack
            if (!hasLibrary) return@launch
            val available =
                runSuspendCatching { releases.newest(LibraryLocation.version(dir)) }
                    .map { pack -> pack?.let { Available.Pack(it) } ?: Available.NoneYet }
                    .getOrElse {
                        warnln { "[SemanticPackViewModel] No pack list: ${it.message}" }
                        Available.Unreachable
                    }
            _state.update { it.copy(available = available) }
            // A pack installed with no number, from folders that held no manifest: not offered again when it is the newest
            val newest = (available as? Available.Pack)?.pack
            if (newest != null && installed is InstalledPack.InUse && installed.pack == null) {
                releases.infoOf(newest)?.let { info -> _state.update { it.copy(installed = InstalledPack.named(dir, installed, info)) } }
            }
            // An earlier pack of the same model and index: the newest comes as a small update of it, when it has one
            newest?.let { updateOf(it, installed) }?.let { update ->
                _state.update { if (it.available == available) it.copy(available = Available.Pack(newest, update)) else it }
            }
        }
    }

    // The small update that makes the pack [installed] the pack [newest]: of an earlier pack in use, when it has one
    private suspend fun updateOf(
        newest: SemanticPackReleases.Available,
        installed: InstalledPack,
    ): PackUpdate? {
        val inUse = installed as? InstalledPack.InUse
        val pack = inUse?.pack ?: return null
        return if (pack < newest.pack) releases.updateOf(newest, pack, inUse.model) else null
    }

    /**
     * Downloads the newest pack for the library and unpacks it, ready for the next start: its small update when the
     * pack in use has one, else the pack whole.
     */
    fun install() {
        val offered = _state.value.available as? Available.Pack ?: return
        val pack = offered.pack
        launchInstall { installer ->
            _state.update { it.copy(work = Work.Downloading(0, offered.update?.size ?: pack.bundleBytes)) }
            // A download that failed keeps its whole files for the next try; one stopped does not
            val source =
                try {
                    installer.download(pack, offered.update) { read, total ->
                        _state.update { it.copy(work = Work.Downloading(read, total)) }
                    }
                } catch (e: CancellationException) {
                    installer.discardDownload()
                    throw e
                }
            try {
                stage(installer, source)
            } catch (e: PackProblem) {
                // An update that does not fit the pack in use: the pack whole is offered instead, for the user to choose
                if (offered.update != null && e !is PackProblem.NoSpace) _state.update { it.copy(available = Available.Pack(pack)) }
                throw e
            } finally {
                installer.discardDownload()
            }
        }
    }

    /** Installs the pack [picked] is a file of, from the user's own files (left as they are). */
    fun import(picked: File) = launchInstall { installer -> stage(installer, installer.resolve(picked)) }

    fun cancel() {
        job?.cancel()
        job = null
        _state.update { it.copy(work = Work.Idle) }
    }

    fun dismiss() = _state.update { it.copy(work = if (it.work is Work.Failed) Work.Idle else it.work, startFailure = null) }

    /**
     * Starts the app again, for the next start to put the waiting pack in place. The single-instance lock goes to the new
     * instance first: it would otherwise find this one still closing and quit, and the pack would wait for a start by hand.
     */
    fun restart() {
        SingleInstanceManager.releaseForHandoff()
        restartApplication()
    }

    fun setPromptAtStart(enabled: Boolean) {
        appSettings.setSemanticPackPromptEnabled(enabled)
        _state.update { it.copy(promptAtStart = enabled) }
    }

    private fun launchInstall(block: suspend (SemanticPackInstaller) -> Unit) {
        if (job?.isActive == true) return
        job =
            viewModelScope
                .launch(Dispatchers.IO) {
                    val installer = SemanticPackInstaller(LibraryLocation.currentDir(appSettings))
                    runSuspendCatching { block(installer) }.onFailure { problem ->
                        warnln(problem) { "[SemanticPackViewModel] Semantic pack not installed: ${problem.message}" }
                        _state.update { it.copy(work = Work.Failed(problem)) }
                    }
                }.apply {
                    // A progress report that came in as it was stopped
                    invokeOnCompletion { cause -> if (cause is CancellationException) _state.update { it.copy(work = Work.Idle) } }
                }
    }

    private suspend fun stage(
        installer: SemanticPackInstaller,
        source: SemanticPackInstaller.Source,
    ) {
        _state.update { it.copy(work = Work.Unpacking(0f), startFailure = null) }
        val staged = installer.stage(source) { progress -> _state.update { it.copy(work = Work.Unpacking(progress)) } }
        installer.schedule()
        _state.update { it.copy(work = Work.Ready(staged.info?.pack)) }
    }
}
