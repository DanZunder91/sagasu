package app.sagasu

import android.app.Application
import app.sagasu.data.AppEntry
import app.sagasu.data.AppIndex
import app.sagasu.data.AppRepository
import app.sagasu.data.UserStore
import app.sagasu.search.IcuTransliterate
import app.sagasu.search.SearchEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class SagasuApp : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var engine: SearchEngine
        private set
    lateinit var repository: AppRepository
        private set
    lateinit var userStore: UserStore
        private set

    /** The searchable app list, rebuilt when apps or the user's names and tags change. */
    lateinit var index: StateFlow<AppIndex>
        private set

    override fun onCreate() {
        super.onCreate()
        engine = SearchEngine(IcuTransliterate())
        userStore = UserStore(this)
        repository = AppRepository(this, scope)
        index = combine(repository.apps, userStore.data) { apps, data -> AppIndex.build(engine, apps, data) }
            .stateIn(scope, SharingStarted.Eagerly, AppIndex.EMPTY)
    }

    fun launch(entry: AppEntry): Boolean {
        val ok = repository.launch(entry)
        if (ok) userStore.recordLaunch(entry.key)
        return ok
    }
}
